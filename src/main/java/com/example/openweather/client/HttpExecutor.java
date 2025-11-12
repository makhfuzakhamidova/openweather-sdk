package com.example.openweather.client;

import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.error.ErrorMapper;
import com.example.openweather.error.NetworkException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * HttpExecutor — низкоуровневый исполнитель HTTP-запросов.
 * Политика:
 *  - НЕ ретраим 4xx (клиентские ошибки) — сразу ErrorMapper.
 *  - Ретраим лишь 5xx, 408, сетевые ошибки (IOException, InterruptedException) с backoff + jitter.
 *  - Уважаем Retry-After для 429/503.
 *  - Ограничиваем суммарное время попыток maxTotalDuration.
 *  - Добавляем заголовок User-Agent и per-request timeouts.
 */
public final class HttpExecutor {
    private static final Set<Integer> RETRIABLE_STATUSES = Set.of(408, 500, 502, 503, 504);

    private final HttpClient http;
    private final Duration perRequestTimeout;
    private final int maxRetries;
    private final Duration backoffInitial;
    private final Duration backoffMax;
    private final double backoffMultiplier;
    private final boolean backoffJitter;
    private final String userAgent;
    private final Duration maxTotalDuration;

    public HttpExecutor(Duration timeout,
                        int maxRetries,
                        Duration backoffInitial,
                        Duration backoffMax,
                        double backoffMultiplier,
                        boolean backoffJitter,
                        String userAgent) {
        this(HttpClient.newBuilder().connectTimeout(timeout).build(),
                timeout, maxRetries, backoffInitial, backoffMax, backoffMultiplier, backoffJitter, userAgent,
                timeout.multipliedBy(3));
    }

    public HttpExecutor(HttpClient httpClient,
                        Duration perRequestTimeout,
                        int maxRetries,
                        Duration backoffInitial,
                        Duration backoffMax,
                        double backoffMultiplier,
                        boolean backoffJitter,
                        String userAgent,
                        Duration maxTotalDuration) {
        this.http = Objects.requireNonNull(httpClient, "httpClient");
        this.perRequestTimeout = Objects.requireNonNull(perRequestTimeout, "perRequestTimeout");
        this.maxRetries = maxRetries;
        this.backoffInitial = Objects.requireNonNull(backoffInitial, "backoffInitial");
        this.backoffMax = Objects.requireNonNull(backoffMax, "backoffMax");
        this.backoffMultiplier = backoffMultiplier;
        this.backoffJitter = backoffJitter;
        this.userAgent = Objects.requireNonNull(userAgent, "userAgent");
        this.maxTotalDuration = Objects.requireNonNull(maxTotalDuration, "maxTotalDuration");
    }

    /**
     * Выполнить GET и вернуть тело JSON.
     * Ретраи выполняются ТОЛЬКО для 5xx/408 и сетевых ошибок.
     * На 429/503 учитывается Retry-After, если он есть.
     */
    public String getJson(String url) throws WeatherSdkException {
        final URI uri = URI.create(url);
        final long deadlineNanos = System.nanoTime() + maxTotalDuration.toNanos();

        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(perRequestTimeout)
                .header("User-Agent", userAgent)
                .GET()
                .build();

        int attempt = 0;
        long sleepMs = backoffInitial.toMillis();

        while (true) {
            attempt++;
            try {
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
                int sc = resp.statusCode();

                if (sc == 200) {
                    return resp.body();
                }

                // 4xx — не ретраим вовсе
                if (sc >= 400 && sc < 500 && sc != 408 && sc != 429) {
                    throw ErrorMapper.fromHttp(sc, resp.body(), "GET " + url);
                }

                // 429 или 503 — учитываем Retry-After (если задан), после чего может быть ретрай
                if (sc == 429 || sc == 503) {
                    Duration retryAfter = parseRetryAfter(resp);
                    if (!retryAfter.isZero() && !retryAfter.isNegative()) {
                        sleepRespectingDeadline(retryAfter, deadlineNanos);
                    }
                }

                // Прочие статусы для ретрая
                if (RETRIABLE_STATUSES.contains(sc) || sc == 429 || sc == 503) {
                    if (attempt > maxRetries || isDeadlineExceeded(deadlineNanos)) {
                        throw ErrorMapper.fromHttp(sc, resp.body(), "GET " + url);
                    }
                    sleepMs = backoffWaitAndGrow(sleepMs, deadlineNanos);
                    continue;
                }

                // Непредусмотренный статус — маппим напрямую
                throw ErrorMapper.fromHttp(sc, resp.body(), "GET " + url);

            } catch (IOException e) {
                // сетевые ошибки — кандидаты на ретрай
                if (attempt > maxRetries || isDeadlineExceeded(deadlineNanos)) {
                    throw new NetworkException("Network error calling: " + url, e);
                }
                // >>> фикс: локально перехватываем InterruptedException при ожидании backoff
                try {
                    sleepMs = backoffWaitAndGrow(sleepMs, deadlineNanos);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new NetworkException("Request interrupted: " + url, ie);
                }
            } catch (InterruptedException ie) {
                // Уважать прерывание — выставить флаг и завершить с ошибкой
                Thread.currentThread().interrupt();
                throw new NetworkException("Request interrupted: " + url, ie);
            }
        }
    }

    private boolean isDeadlineExceeded(long deadlineNanos) {
        return System.nanoTime() > deadlineNanos;
    }

    private long nextBackoffWithJitter(long currentMs) {
        long capped = Math.min(backoffMax.toMillis(), currentMs);
        long jitter = backoffJitter
                ? ThreadLocalRandom.current().nextLong(0, Math.max(1, capped / 2))
                : 0;
        return capped + jitter;
    }

    private long growBackoff(long currentMs) {
        long grown = (long) (currentMs * backoffMultiplier);
        return Math.min(backoffMax.toMillis(), Math.max(backoffInitial.toMillis(), grown));
    }

    private long backoffWaitAndGrow(long currentMs, long deadlineNanos) throws InterruptedException {
        long waitMs = nextBackoffWithJitter(currentMs);
        sleepRespectingDeadline(Duration.ofMillis(waitMs), deadlineNanos);
        return growBackoff(currentMs);
    }

    private void sleepRespectingDeadline(Duration wait, long deadlineNanos) throws InterruptedException {
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) return;
        long waitNanos = Math.min(wait.toNanos(), remainingNanos);
        long ms = waitNanos / 1_000_000L;
        int ns = (int) (waitNanos - ms * 1_000_000L);
        if (ms > 0 || ns > 0) {
            Thread.sleep(ms, ns);
        }
    }

    private Duration parseRetryAfter(HttpResponse<?> resp) {
        String ra = resp.headers().firstValue("Retry-After").orElse(null);
        if (ra == null || ra.isBlank()) return Duration.ZERO;

        // 1) delta-seconds
        try {
            long seconds = Long.parseLong(ra.trim());
            return Duration.ofSeconds(Math.max(0, seconds));
        } catch (NumberFormatException ignore) {
            // 2) HTTP-date
            try {
                OffsetDateTime when = OffsetDateTime.parse(ra, DateTimeFormatter.RFC_1123_DATE_TIME);
                Duration d = Duration.between(OffsetDateTime.now(), when);
                return d.isNegative() ? Duration.ZERO : d;
            } catch (DateTimeParseException ignored) {
                return Duration.ZERO;
            }
        }
    }
}
