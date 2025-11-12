package com.example.openweather.sdk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тесты разборщика единиц измерения {@link WeatherUnits}.
 * Проверяет:
 * - корректный парсинг стандартных значений (без учета регистра);
 * - отказ для неизвестных значений;
 * - соответствие строк параметров значениям OpenWeather (param()).
 */
class WeatherUnitsParsingTest {

    /**
     * Должен корректно парсить standard/metric/imperial, игнорируя регистр.
     */
    @Test
    void parsesStandardMetricImperialCaseInsensitive() {
        assertEquals(WeatherUnits.STANDARD, WeatherUnits.fromString("standard"));
        assertEquals(WeatherUnits.STANDARD, WeatherUnits.fromString("STANDARD"));
        assertEquals(WeatherUnits.METRIC, WeatherUnits.fromString("metric"));
        assertEquals(WeatherUnits.IMPERIAL, WeatherUnits.fromString("imperial"));
    }

    /**
     * Неизвестные обозначения должны приводить к IllegalArgumentException.
     */
    @Test
    void rejectsUnknownUnits() {
        var ex = assertThrows(IllegalArgumentException.class, () -> WeatherUnits.fromString("si"));
        assertTrue(ex.getMessage().toLowerCase().contains("unsupported"));
    }

    /**
     * Значение param() должно совпадать с ожидаемым query-параметром OpenWeather.
     */
    @Test
    void paramMatchesOpenWeatherQuery() {
        assertEquals("standard", WeatherUnits.STANDARD.param());
        assertEquals("metric", WeatherUnits.METRIC.param());
        assertEquals("imperial", WeatherUnits.IMPERIAL.param());
    }

    /**
     * Проверяет, что null или пустая строка дают STANDARD по умолчанию.
     */
    @Test
    void nullOrBlankYieldStandard() {
        assertEquals(WeatherUnits.STANDARD, WeatherUnits.fromString(null));
        assertEquals(WeatherUnits.STANDARD, WeatherUnits.fromString("  "));
    }

}
