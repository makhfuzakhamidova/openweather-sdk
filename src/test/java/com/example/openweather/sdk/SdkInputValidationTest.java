package com.example.openweather.sdk;

import com.example.openweather.error.WeatherSdkException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Валидируем пользовательский ввод и дефолты конфигурации SDK.
 */
public class SdkInputValidationTest {

    @AfterEach
    void tearDown() {
        // На случай, если тест создал экземпляр — снимаем его с реестра.
        WeatherSdk.delete("key-validation");
        WeatherSdk.delete("K");
    }

    /** Пустое/пробельное имя города должно отклоняться. */
    @Test
    void blankCityRejected() throws Exception {
        var cfg = WeatherConfig.builder("key-validation", WeatherMode.ON_DEMAND).build();
        var sdk = WeatherSdk.getInstance(cfg);

        var ex = assertThrows(WeatherSdkException.class, () -> sdk.getCurrentWeather("   "));
        assertTrue(ex.getMessage().toLowerCase().contains("city"));
    }

    /** null в имени города должен приводить к осмысленной ошибке. */
    @Test
    void nullCityRejected() throws Exception {
        var cfg = WeatherConfig.builder("key-validation", WeatherMode.ON_DEMAND).build();
        var sdk = WeatherSdk.getInstance(cfg);

        var ex = assertThrows(WeatherSdkException.class, () -> sdk.getCurrentWeather(null));
        assertTrue(ex.getMessage().toLowerCase().contains("city"));
    }

    /** Проверяем дефолтные значения конфигурации. */
    @Test
    void configDefaults() {
        var cfg = WeatherConfig.builder("K", WeatherMode.ON_DEMAND).build();

        assertEquals(java.time.Duration.ofMinutes(10), cfg.ttl(), "TTL по умолчанию");
        assertEquals(10, cfg.maxCities(), "макс. городов по умолчанию");
        assertEquals(java.time.Duration.ofSeconds(60), cfg.pollingInterval(), "интервал поллера по умолчанию");
    }
}
