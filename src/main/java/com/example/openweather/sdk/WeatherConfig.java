package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;

import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Конфигурация SDK.
 * Упрощения:
 * - Группировка политик в value-объекты NetworkPolicy и PollerPolicy (читабельнее).
 * - Возможность передать pollerThreadFactory (для твоего PollerThreadFactory).
 * - Небьющиеся изменения: старые геттеры сохранены и делегируют в policy.
 * - Добавлены мягкие опции геокодинга: countryCode/limit (по умолчанию не меняют поведение).
 */
public final class WeatherConfig {
    // === Core ===
    private final String apiKey;
    private final WeatherMode mode;
    private final Duration ttl;
    private final int maxCities;
    private final Duration pollingInterval; // период вызовов поллера (если включён)

    private final WeatherUnits units;
    private final String lang;

    // === Policies (внутри сгруппировано, но наружу есть старые геттеры) ===
    private final NetworkPolicy network;
    private final PollerPolicy poller;

    // === Geocoding (опционально) ===
    private final String geocodeCountryCode; // например "RU", "NL"
    private final int geocodeLimit;          // 0/1 — старое поведение: берём первый

    // DI hook
    private final Supplier<OpenWeatherClient> clientFactory;

    // ===== Value-объекты =====
    public record NetworkPolicy(
            Duration requestTimeout,
            int maxRetries,
            Duration backoffInitial,
            Duration backoffMax,
            double backoffMultiplier,
            boolean backoffJitter,
            String userAgent,
            Duration maxTotalDuration // ограничение на суммарную длительность ретраев
    ) {
        public NetworkPolicy {
            Objects.requireNonNull(requestTimeout, "requestTimeout");
            Objects.requireNonNull(backoffInitial, "backoffInitial");
            Objects.requireNonNull(backoffMax, "backoffMax");
            Objects.requireNonNull(userAgent, "userAgent");
            Objects.requireNonNull(maxTotalDuration, "maxTotalDuration");
            if (maxRetries < 0) throw new IllegalArgumentException("maxRetries must be >= 0");
            if (backoffMultiplier <= 0) throw new IllegalArgumentException("backoffMultiplier must be > 0");
        }
    }

    public record PollerPolicy(
            Duration freshSkipWindow,
            Duration backoffInitial,
            Duration backoffMax,
            double backoffMultiplier,
            java.util.concurrent.ThreadFactory threadFactory // новый способ прокинуть фабрику потоков
    ) {
        public PollerPolicy {
            Objects.requireNonNull(freshSkipWindow, "freshSkipWindow");
            Objects.requireNonNull(backoffInitial, "backoffInitial");
            Objects.requireNonNull(backoffMax, "backoffMax");
            // threadFactory может быть null -> будет фабрика по умолчанию в WeatherPoller
            if (backoffMultiplier <= 0) throw new IllegalArgumentException("backoffMultiplier must be > 0");
        }
    }

    private WeatherConfig(Builder b) {
        this.apiKey = Objects.requireNonNull(b.apiKey, "apiKey");
        this.mode = Objects.requireNonNull(b.mode, "mode");
        this.ttl = Objects.requireNonNull(b.ttl, "ttl");
        this.maxCities = b.maxCities;
        this.pollingInterval = Objects.requireNonNull(b.pollingInterval, "pollingInterval");
        if (apiKey.isBlank()) throw new IllegalArgumentException("apiKey must not be blank");
        if (maxCities <= 0) throw new IllegalArgumentException("maxCities must be > 0");
        if (pollingInterval.isNegative()) throw new IllegalArgumentException("pollingInterval must be >= 0");

        this.units = Objects.requireNonNull(b.units, "units");
        this.lang = Objects.requireNonNull(b.lang, "lang");

        // Network policy (с дефолтным maxTotalDuration ~3*timeout, если не задан)
        Duration mtd = (b.maxTotalDuration != null) ? b.maxTotalDuration : b.requestTimeout.multipliedBy(3);
        this.network = new NetworkPolicy(
                b.requestTimeout, b.maxRetries, b.backoffInitial, b.backoffMax,
                b.backoffMultiplier, b.backoffJitter, b.userAgent, mtd
        );

        this.poller = new PollerPolicy(
                b.pollerFreshSkipWindow, b.pollerBackoffInitial, b.pollerBackoffMax,
                b.pollerBackoffMultiplier, b.pollerThreadFactory
        );

        // Geocoding
        this.geocodeCountryCode = b.geocodeCountryCode;
        this.geocodeLimit = b.geocodeLimit;

        this.clientFactory = b.clientFactory;
    }

    public static Builder builder(String apiKey, WeatherMode mode) {
        return new Builder(apiKey, mode);
    }

    // ===== Публичные геттеры (совместимость) =====
    public String apiKey() { return apiKey; }
    public WeatherMode mode() { return mode; }
    public Duration ttl() { return ttl; }
    public int maxCities() { return maxCities; }
    public Duration pollingInterval() { return pollingInterval; }

    public WeatherUnits units() { return units; }
    public String lang() { return lang; }

    // — сетевые (делегируют в policy)
    public Duration requestTimeout() { return network.requestTimeout(); }
    public int maxRetries() { return network.maxRetries(); }
    public Duration backoffInitial() { return network.backoffInitial(); }
    public Duration backoffMax() { return network.backoffMax(); }
    public double backoffMultiplier() { return network.backoffMultiplier(); }
    public boolean backoffJitter() { return network.backoffJitter(); }
    public String userAgent() { return network.userAgent(); }
    public Duration maxTotalDuration() { return network.maxTotalDuration(); }

    // — поллер
    public Duration pollerFreshSkipWindow() { return poller.freshSkipWindow(); }
    public Duration pollerBackoffInitial() { return poller.backoffInitial(); }
    public Duration pollerBackoffMax() { return poller.backoffMax(); }
    public double pollerBackoffMultiplier() { return poller.backoffMultiplier(); }
    public java.util.concurrent.ThreadFactory pollerThreadFactory() { return poller.threadFactory(); }

    // — геокодинг
    public String geocodeCountryCode() { return geocodeCountryCode; }
    public int geocodeLimit() { return geocodeLimit; }

    public Supplier<OpenWeatherClient> clientFactory() { return clientFactory; }

    // Для удобства — доступ к сгруппированным политикам
    public NetworkPolicy networkPolicy() { return network; }
    public PollerPolicy pollerPolicy() { return poller; }

    // ===== Builder =====
    public static final class Builder {
        private final String apiKey;
        private final WeatherMode mode;

        // core
        private Duration ttl = Duration.ofMinutes(10);
        private int maxCities = 10;
        private Duration pollingInterval = Duration.ofSeconds(60);

        private WeatherUnits units = WeatherUnits.STANDARD;
        private String lang = "en";

        // network
        private Duration requestTimeout = Duration.ofSeconds(15);
        private int maxRetries = 2;
        private Duration backoffInitial = Duration.ofMillis(200);
        private Duration backoffMax = Duration.ofSeconds(2);
        private double backoffMultiplier = 2.0;
        private boolean backoffJitter = true;
        private String userAgent = "OpenWeather-SDK/1.0 (+https://example.com)";
        private Duration maxTotalDuration = null; // если null — будет 3*requestTimeout

        // poller
        private Duration pollerFreshSkipWindow = Duration.ofSeconds(30);
        private Duration pollerBackoffInitial = Duration.ofSeconds(5);
        private Duration pollerBackoffMax = Duration.ofMinutes(5);
        private double pollerBackoffMultiplier = 2.0;
        private java.util.concurrent.ThreadFactory pollerThreadFactory = null;

        // geocoding
        private String geocodeCountryCode = null;
        private int geocodeLimit = 1; // 1 — поведение «берём первый», 0/1 одинаково трактуем в клиенте

        // DI
        private Supplier<OpenWeatherClient> clientFactory = null;

        private Builder(String apiKey, WeatherMode mode) {
            this.apiKey = apiKey;
            this.mode = mode;
        }

        // core
        public Builder ttl(Duration ttl) { this.ttl = ttl; return this; }
        public Builder maxCities(int maxCities) { this.maxCities = maxCities; return this; }
        public Builder pollingInterval(Duration pollingInterval) { this.pollingInterval = pollingInterval; return this; }

        // units/lang
        public Builder units(WeatherUnits units) { this.units = units; return this; }
        public Builder lang(String lang) { this.lang = lang; return this; }

        // network
        public Builder requestTimeout(Duration timeout) { this.requestTimeout = timeout; return this; }
        public Builder maxRetries(int n) { this.maxRetries = n; return this; }
        public Builder backoffInitial(Duration d) { this.backoffInitial = d; return this; }
        public Builder backoffMax(Duration d) { this.backoffMax = d; return this; }
        public Builder backoffMultiplier(double m) { this.backoffMultiplier = m; return this; }
        public Builder backoffJitter(boolean j) { this.backoffJitter = j; return this; }
        public Builder userAgent(String ua) { this.userAgent = ua; return this; }
        /** Опционально ограничиваем суммарную длительность попыток (по умолчанию ~3*requestTimeout). */
        public Builder maxTotalDuration(Duration d) { this.maxTotalDuration = d; return this; }

        // poller tuning
        public Builder pollerFreshSkipWindow(Duration d){ this.pollerFreshSkipWindow = d; return this; }
        public Builder pollerBackoffInitial(Duration d){ this.pollerBackoffInitial = d; return this; }
        public Builder pollerBackoffMax(Duration d){ this.pollerBackoffMax = d; return this; }
        public Builder pollerBackoffMultiplier(double m){ this.pollerBackoffMultiplier = m; return this; }
        /** Прокинуть фабрику потоков для поллера (например, новый PollerThreadFactory(\"openweather-poller\")). */
        public Builder pollerThreadFactory(java.util.concurrent.ThreadFactory tf){ this.pollerThreadFactory = tf; return this; }

        // geocoding
        public Builder geocodeCountryCode(String cc){ this.geocodeCountryCode = cc; return this; }
        public Builder geocodeLimit(int limit){ this.geocodeLimit = limit; return this; }

        // DI
        public Builder clientFactory(Supplier<OpenWeatherClient> supplier) { this.clientFactory = supplier; return this; }

        public WeatherConfig build() { return new WeatherConfig(this); }
    }
}
