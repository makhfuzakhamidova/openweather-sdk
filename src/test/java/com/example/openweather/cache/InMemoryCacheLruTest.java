package com.example.openweather.cache;

import com.example.openweather.model.WeatherResponse;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тесты LRU-поведения InMemoryCache.
 * Проверяется корректность вытеснения наименее недавно использованного ключа.
 */
public class InMemoryCacheLruTest {

    /**
     * Сценарий:
     * A, B → get(A) → C.
     * После чтения A становится MRU, поэтому вытесниться должен B.
     */
    @Test
    void lruEvicts() {
        var cache = new InMemoryCache(2, Duration.ofMinutes(10));
        var r = new WeatherResponse(
                new WeatherResponse.Weather(null,null),
                new WeatherResponse.Temperature(null,null),
                null, new WeatherResponse.Wind(null),
                null, new WeatherResponse.Sys(null,null), null, null);
        cache.put("A", r);
        cache.put("B", r);
        cache.get("A");       // A становится MRU
        cache.put("C", r);    // должен вытеснить B

        assertTrue(cache.get("A").isPresent());
        assertTrue(cache.get("B").isEmpty(), "B should be evicted");
        assertTrue(cache.get("C").isPresent());
    }
}
