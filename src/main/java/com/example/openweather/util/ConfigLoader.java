package com.example.openweather.util;

import com.example.openweather.sdk.WeatherConfig;
import com.example.openweather.sdk.WeatherMode;
import com.example.openweather.sdk.WeatherUnits;

import java.io.InputStream;
import java.time.Duration;
import java.util.Locale;
import java.util.Properties;

/**
 * Загрузка application.properties и построение WeatherConfig.
 * Поддерживает инлайн-комментарии вида:  key=value   # комментарий
 */
public final class ConfigLoader {

    private static final Properties props = new Properties();

    static {
        try (InputStream is = ConfigLoader.class.getClassLoader()
                .getResourceAsStream("application.properties")) {
            if (is == null) {
                throw new IllegalStateException("application.properties not found in classpath");
            }
            props.load(is);
        } catch (Exception e) {
            throw new RuntimeException("Failed to load application.properties", e);
        }
    }

    private ConfigLoader() {}

    /** Возвращает «сырое» значение из properties (без очистки). */
    public static String get(String key) {
        return props.getProperty(key);
    }

    /** Собирает WeatherConfig из properties. */
    public static WeatherConfig buildConfig() {
        // === Обязательные поля ===
        String apiKey = requireClean("weather.api.key");

        String modeRaw = readClean("weather.mode", "ON_DEMAND")
                .toUpperCase(Locale.ROOT);
        WeatherMode mode = WeatherMode.valueOf(modeRaw);

        // === Units / Lang ===
        String unitsRaw = readClean("weather.units", "standard").toLowerCase(Locale.ROOT);
        WeatherUnits units = WeatherUnits.fromString(unitsRaw);
        String lang = readClean("weather.lang", "en");

        // === Кэш ===
        Duration ttl = readDuration("weather.ttl", "PT10M");
        int maxCities = readInt("weather.maxCities", 10);

        // === Поллер ===
        Duration pollingInterval = readDuration("weather.pollingInterval", "PT60S");
        Duration freshSkipWindow = readDuration("poller.freshSkipWindow", "PT30S");
        Duration pollerBackoffInitial = readDuration("poller.backoffInitial", "PT5S");
        Duration pollerBackoffMax = readDuration("poller.backoffMax", "PT5M");
        double pollerBackoffMultiplier = readDouble("poller.backoffMultiplier", 2.0);

        // === Сеть / ретраи ===
        Duration requestTimeout = readDuration("network.requestTimeout", "PT15S");
        int maxRetries = readInt("network.maxRetries", 2);
        Duration netBackoffInitial = readDuration("network.backoffInitial", "PT0.2S");
        Duration netBackoffMax = readDuration("network.backoffMax", "PT2S");
        double netBackoffMultiplier = readDouble("network.backoffMultiplier", 2.0);
        boolean netBackoffJitter = readBool("network.backoffJitter", true);
        String userAgent = readClean("network.userAgent", "OpenWeather-SDK/1.0 (+https://example.com)");

        // Сборка конфигурации
        return WeatherConfig.builder(apiKey, mode)
                // core
                .ttl(ttl)
                .maxCities(maxCities)
                .pollingInterval(pollingInterval)
                // units/lang
                .units(units)
                .lang(lang)
                // network
                .requestTimeout(requestTimeout)
                .maxRetries(maxRetries)
                .backoffInitial(netBackoffInitial)
                .backoffMax(netBackoffMax)
                .backoffMultiplier(netBackoffMultiplier)
                .backoffJitter(netBackoffJitter)
                .userAgent(userAgent)
                // poller tuning
                .pollerFreshSkipWindow(freshSkipWindow)
                .pollerBackoffInitial(pollerBackoffInitial)
                .pollerBackoffMax(pollerBackoffMax)
                .pollerBackoffMultiplier(pollerBackoffMultiplier)
                .build();
    }

    /* ================= helpers ================= */

    /** Берёт значение и обрезает инлайн-комментарии (# ...), trim. Если нет — возвращает defaultVal. */
    private static String readClean(String key, String defaultVal) {
        String raw = props.getProperty(key);
        if (raw == null) return defaultVal;
        return stripInlineComment(raw).trim();
    }

    /** То же, но кидает IAE, если ключ отсутствует/пустой. */
    private static String requireClean(String key) {
        String v = readClean(key, null);
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return v;
    }

    private static Duration readDuration(String key, String defIso8601) {
        String s = readClean(key, defIso8601);
        try {
            return Duration.parse(s);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid duration for '" + key + "': " + s, e);
        }
    }

    private static int readInt(String key, int defVal) {
        String s = readClean(key, String.valueOf(defVal));
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid int for '" + key + "': " + s, e);
        }
    }

    private static double readDouble(String key, double defVal) {
        String s = readClean(key, String.valueOf(defVal));
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid double for '" + key + "': " + s, e);
        }
    }

    private static boolean readBool(String key, boolean defVal) {
        String s = readClean(key, String.valueOf(defVal));
        return Boolean.parseBoolean(s);
    }

    /** Удаляет инлайн-комментарий, начинающийся с символа '#'. */
    private static String stripInlineComment(String raw) {
        int hash = raw.indexOf('#');
        return (hash >= 0) ? raw.substring(0, hash) : raw;
    }
}
