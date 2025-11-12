package com.example.openweather.sdk;

import java.util.Locale;

/**
 * Единицы измерения для OpenWeather:
 * <ul>
 *   <li>standard — температура в Кельвинах (по умолчанию)</li>
 *   <li>metric — температура в Цельсиях</li>
 *   <li>imperial — температура в Фаренгейтах</li>
 * </ul>
 */
public enum WeatherUnits {
    STANDARD("standard"),
    METRIC("metric"),
    IMPERIAL("imperial");

    private final String param;

    WeatherUnits(String p) {
        this.param = p;
    }

    /** Возвращает строку, которая реально используется в HTTP-запросе. */
    public String param() {
        return param;
    }

    /**
     * Строгое преобразование строки в enum.
     * null/пустая строка -> STANDARD.
     * Неизвестное значение -> IllegalArgumentException (fail-fast с подсказкой).
     */
    public static WeatherUnits fromString(String s) {
        if (s == null) return STANDARD;
        String v = s.trim().toLowerCase(java.util.Locale.ROOT);
        if (v.isEmpty()) return STANDARD;
        return switch (v) {
            case "standard" -> STANDARD;
            case "metric"   -> METRIC;
            case "imperial" -> IMPERIAL;
            default -> throw new IllegalArgumentException(
                    "Unsupported units: " + s + " (allowed: standard, metric, imperial)"
            );
        };
    }
}
