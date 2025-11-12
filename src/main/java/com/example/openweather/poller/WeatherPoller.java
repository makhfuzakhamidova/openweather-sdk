package com.example.openweather.poller;

import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.cache.WeatherCache;
import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.error.InvalidApiKeyException;
import com.example.openweather.error.RateLimitedException;
import com.example.openweather.model.WeatherResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Периодически обновляет кэш для уже известных городов:
 *  - fresh-skip: пропускаем города, недавно успешно обновлённые;
 *  - per-city backoff: накапливаем задержку после повторных ошибок;
 *  - поток планировщика — демон с понятным именем (PollerThreadFactory).
 */
public final class WeatherPoller implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(WeatherPoller.class);

    private final OpenWeatherClient client;
    private final WeatherCache cache;

    private final Duration period;
    private final Duration freshSkipWindow;
    private final Duration backoffInitial;
    private final Duration backoffMax;
    private final double backoffMultiplier;

    private final ScheduledExecutorService exec;
    private final AtomicBoolean started = new AtomicBoolean(false);
    private volatile ScheduledFuture<?> task;

    /** Накапливаем состояние по каждому городу. */
    private static final class CityState {
        int failures;                  // последовательные ошибки
        long nextAllowedAtMillis;      // когда разрешено снова дергать город (backoff)
        long lastSuccessAtMillis;      // когда последний раз был успех (для fresh-skip)
    }

    private final ConcurrentMap<String, CityState> states = new ConcurrentHashMap<>();

    public WeatherPoller(OpenWeatherClient client,
                         WeatherCache cache,
                         Duration period,
                         Duration freshSkipWindow,
                         Duration backoffInitial,
                         Duration backoffMax,
                         double backoffMultiplier,
                         ThreadFactory threadFactory) {
        this.client = Objects.requireNonNull(client, "client");
        this.cache = Objects.requireNonNull(cache, "cache");
        this.period = Objects.requireNonNull(period, "period");
        this.freshSkipWindow = Objects.requireNonNull(freshSkipWindow, "freshSkipWindow");
        this.backoffInitial = Objects.requireNonNull(backoffInitial, "backoffInitial");
        this.backoffMax = Objects.requireNonNull(backoffMax, "backoffMax");
        this.backoffMultiplier = backoffMultiplier <= 0 ? 2.0 : backoffMultiplier;

        // если не дали внешнюю — используем дефолтную фабрику
        ThreadFactory tf = (threadFactory != null)
                ? threadFactory
                : new PollerThreadFactory("weather-poller");

        // ВАЖНО: используем именно tf
        this.exec = Executors.newSingleThreadScheduledExecutor(tf);

        start();
    }

    public WeatherPoller(OpenWeatherClient client,
                         WeatherCache cache,
                         Duration period,
                         Duration freshSkipWindow,
                         Duration backoffInitial,
                         Duration backoffMax,
                         double backoffMultiplier) {
        this(client, cache, period, freshSkipWindow, backoffInitial, backoffMax, backoffMultiplier, null);
    }

    /* ===== lifecycle ===== */

    private void start() {
        if (started.compareAndSet(false, true)) {
            this.task = exec.scheduleAtFixedRate(this::tickSafe,
                    0L, period.toMillis(), TimeUnit.MILLISECONDS);
            log.info("WeatherPoller started with period {} ms", period.toMillis());
        }
    }

    @Override
    public void close() {
        ScheduledFuture<?> t = this.task;
        if (t != null) {
            t.cancel(false); // не прерываем, даём тиканью закончить
        }
        exec.shutdownNow();
        log.info("WeatherPoller stopping…");
    }

    private void tickSafe() {
        try {
            tick();
        } catch (Throwable e) {
            log.warn("WeatherPoller tick failed: {}", e.toString());
        }
    }

    private void tick() {
        final Map<String, WeatherCache.Entry> snap = cache.snapshot();
        if (snap.isEmpty()) return;

        final long now = System.currentTimeMillis();

        for (String cityKey : snap.keySet()) {
            CityState st = states.computeIfAbsent(cityKey, k -> new CityState());

            // Инициализируем lastSuccessAtMillis по «свежести» данных в кэше
            WeatherCache.Entry entry = snap.get(cityKey);
            if (entry != null) {
                long seen = entry.updatedAt().toEpochMilli();
                if (seen > st.lastSuccessAtMillis) st.lastSuccessAtMillis = seen;
            }

            // backoff: рано — пропускаем
            if (now < st.nextAllowedAtMillis) {
                if (log.isDebugEnabled()) {
                    log.debug("Poller skip by backoff city='{}' until {} ({} ms left)",
                            cityKey, st.nextAllowedAtMillis, (st.nextAllowedAtMillis - now));
                }
                continue;
            }

            // fresh-skip: недавно успешно обновляли — пропускаем
            if (st.lastSuccessAtMillis > 0 &&
                    (now - st.lastSuccessAtMillis) < freshSkipWindow.toMillis()) {
                if (log.isDebugEnabled()) {
                    log.debug("Poller fresh-skip city='{}' (age={} ms < window {} ms)",
                            cityKey, (now - st.lastSuccessAtMillis), freshSkipWindow.toMillis());
                }
                continue;
            }

            // тянем актуальную погоду и обновляем кэш
            try {
                WeatherResponse r = client.fetchByCity(cityKey);
                cache.put(cityKey, r);

                st.failures = 0;
                st.nextAllowedAtMillis = 0L;
                st.lastSuccessAtMillis = now;

                if (log.isDebugEnabled()) {
                    log.debug("Poller updated city='{}' ok", cityKey);
                }
            } catch (InvalidApiKeyException e) {
                applyFailure(st, now, true);
                log.warn("Poller invalid API key for '{}': {}. Backing off.", cityKey, e.getMessage());
            } catch (RateLimitedException e) {
                applyFailure(st, now, false);
                log.warn("Poller rate-limited (429) for '{}': {}. Backing off.", cityKey, e.getMessage());
            } catch (WeatherSdkException e) {
                applyFailure(st, now, false);
                log.warn("Poller failed for '{}': {}. Backing off.", cityKey, e.getMessage());
            }
        }
    }

    /* ===== backoff helpers ===== */

    private void applyFailure(CityState st, long now, boolean longBackoff) {
        st.failures++;
        Duration base = longBackoff ? backoffMax : backoffInitial;
        long nextDelayMs;
        if (st.failures <= 1) {
            nextDelayMs = base.toMillis();
        } else {
            double pow = Math.pow(backoffMultiplier, st.failures - 1);
            long exp = (long) (base.toMillis() * pow);
            nextDelayMs = Math.min(exp, backoffMax.toMillis());
        }
        st.nextAllowedAtMillis = now + nextDelayMs;
    }
}
