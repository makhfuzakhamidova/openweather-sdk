package com.example.openweather.sdk;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Точечные проверки дефолтов в политиках и настройках геокодинга.
 */
class WeatherConfigPolicyDefaultsTest {

    /** По умолчанию maxTotalDuration = 3 * requestTimeout. */
    @Test
    void maxTotalDurationDefaultsToTripleTimeout() {
        var cfg = WeatherConfig.builder("K", WeatherMode.ON_DEMAND)
                .requestTimeout(Duration.ofMillis(200))
                .build();

        assertEquals(Duration.ofMillis(600), cfg.maxTotalDuration());
    }

    /** Фабрика потоков поллера может быть не задана (null). */
    @Test
    void pollerThreadFactoryMayBeNull() {
        var cfg = WeatherConfig.builder("K", WeatherMode.POLLING).build();
        assertNull(cfg.pollerThreadFactory());
    }

    /** Дефолты геокодинга: limit=1, countryCode=null. */
    @Test
    void geocodingDefaults() {
        var cfg = WeatherConfig.builder("K", WeatherMode.ON_DEMAND).build();
        assertEquals(1, cfg.geocodeLimit());
        assertNull(cfg.geocodeCountryCode());
    }
}
