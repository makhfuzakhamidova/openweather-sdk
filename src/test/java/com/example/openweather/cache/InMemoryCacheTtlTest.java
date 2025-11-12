package com.example.openweather.cache;

import com.example.openweather.model.WeatherResponse;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тесты механизма TTL в InMemoryCache.
 * Проверяется, что элемент исчезает после истечения срока.
 */
public class InMemoryCacheTtlTest {

    /**
     * Сценарий:
     * - Кладём элемент с TTL=100 мс.
     * - Убеждаемся, что он доступен сразу.
     * - Ждём дольше TTL.
     * - Значение должно исчезнуть.
     */
    @Test
    void ttlExpires() throws Exception {
        var cache = new InMemoryCache(10, Duration.ofMillis(100));
        var resp = new WeatherResponse(
                new WeatherResponse.Weather("Clouds", "overcast"),
                new WeatherResponse.Temperature(280.0, 279.0),
                10000, new WeatherResponse.Wind(3.0),
                123L, new WeatherResponse.Sys(1L, 2L), 3600, "Test");
        cache.put("City", resp);
        assertTrue(cache.get("City").isPresent());
        Thread.sleep(180);
        assertTrue(cache.get("City").isEmpty(), "Expected TTL to expire");
    }
}
