package com.example.openweather.sdk;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет именно валидацию входных параметров билдера WeatherConfig.
 * Детали дефолтов перенесены в отдельные тесты.
 */
public class WeatherConfigValidationTest {

    /** Пустой apiKey запрещён. */
    @Test
    void builderRejectsBlankApiKey() {
        assertThrows(IllegalArgumentException.class,
                () -> WeatherConfig.builder("  ", WeatherMode.ON_DEMAND).build());
    }

    /** maxCities должен быть > 0. */
    @Test
    void builderRejectsZeroMaxCities() {
        assertThrows(IllegalArgumentException.class,
                () -> WeatherConfig.builder("KEY", WeatherMode.ON_DEMAND)
                        .maxCities(0)
                        .build());
    }

    /** pollingInterval не может быть отрицательным. */
    @Test
    void builderRejectsNegativePollingInterval() {
        assertThrows(IllegalArgumentException.class,
                () -> WeatherConfig.builder("KEY", WeatherMode.ON_DEMAND)
                        .pollingInterval(Duration.ofSeconds(-1))
                        .build());
    }

    /** Положительные значения backoffMultiplier/ maxRetries проходят. */
    @Test
    void acceptsPositiveBackoffAndNonNegativeRetries() {
        assertDoesNotThrow(() ->
                WeatherConfig.builder("K", WeatherMode.ON_DEMAND)
                        .backoffMultiplier(1.5)
                        .maxRetries(0)
                        .build());
    }

    /** Успешная сборка на валидных параметрах. */
    @Test
    void validBuilderBuildsSuccessfully() {
        assertDoesNotThrow(() ->
                WeatherConfig.builder("KEY", WeatherMode.ON_DEMAND)
                        .maxCities(5)
                        .pollingInterval(Duration.ofSeconds(1))
                        .build());
    }
}
