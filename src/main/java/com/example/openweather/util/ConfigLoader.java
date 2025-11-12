package com.example.openweather.util;

import com.example.openweather.sdk.*;

import java.io.InputStream;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;

/**
 * Загрузчик конфигурации из application.properties и построитель WeatherConfig.
 */
public final class ConfigLoader {

    private static final Properties props = new Properties();

    static {
        try (InputStream is = ConfigLoader.class.getClassLoader()
                .getResourceAsStream("application.properties")) {

            if (is == null) {
                throw new RuntimeException("application.properties not found in classpath");
            }
            props.load(is);

        } catch (Exception e) {
            throw new RuntimeException("Failed to load application.properties", e);
        }
    }

    private ConfigLoader() {}

    public static String get(String key) {
        return props.getProperty(key);
    }

    public static WeatherConfig buildConfig() {
        String apiKey = require("weather.api.key");

        // аккуратно разбираем режим, игнорируя инлайн-комментарии
        String modeRaw = readClean("weather.mode", "ON_DEMAND");
        WeatherMode mode = WeatherMode.valueOf(modeRaw.toUpperCase(Locale.ROOT));

        // units/lang
        String unitsRaw = readClean("weather.units", "standard");
        WeatherUnits units = WeatherUnits.fromString(unitsRaw);

        String lang = readClean("weather.lang", "en");

        // числа
        int maxCities = Integer.parseInt(readClean("weather.max.cities", "10"));
        long ttlMin = Long.parseLong(readClean("weather.ttl.minutes", "10"));
        long pollSec = Long.parseLong(readClean("weather.polling.interval.seconds", "60"));

        return WeatherConfig.builder(apiKey, mode)
                .units(units)
                .lang(lang)
                .ttl(Duration.ofMinutes(ttlMin))
                .maxCities(maxCities)
                .pollingInterval(Duration.ofSeconds(pollSec))
                .build();
    }

    /** Читает свойство, убирая инлайн-комментарии ('#' или ';') и лишние пробелы. */
    private static String readClean(String key, String def) {
        String v = props.getProperty(key, def);
        if (v == null) return def;
        v = stripInlineComments(v);
        return v.trim();
    }

    private static String stripInlineComments(String s) {
        int i = s.indexOf('#');
        if (i >= 0) s = s.substring(0, i);
        i = s.indexOf(';');
        if (i >= 0) s = s.substring(0, i);
        return s;
    }

    private static String require(String key) {
        String val = props.getProperty(key);
        if (val == null || stripInlineComments(val).trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return stripInlineComments(val).trim();
    }
}
