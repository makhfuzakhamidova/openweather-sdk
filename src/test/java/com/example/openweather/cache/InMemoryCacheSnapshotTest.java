package com.example.openweather.cache;

import com.example.openweather.model.WeatherResponse;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Тесты поведения snapshot() у InMemoryCache.
 * snapshot должен быть неизменяемым и не зависеть от дальнейших обновлений кэша.
 */
public class InMemoryCacheSnapshotTest {

    /**
     * Сценарий:
     * 1) Берём snapshot после добавления A.
     * 2) Проверяем, что snapshot нельзя модифицировать.
     * 3) Добавляем B в кэш — snapshot не должен его содержать.
     */
    @Test
    void snapshotIsUnmodifiableAndIndependent() {
        var cache = new InMemoryCache(10, Duration.ofMinutes(10));
        var r = new WeatherResponse(new WeatherResponse.Weather("C","d"),
                new WeatherResponse.Temperature(1.0,1.0), 1,
                new WeatherResponse.Wind(1.0), 1L, new WeatherResponse.Sys(1L,2L),
                0, "A");
        cache.put("A", r);

        var snap = cache.snapshot();
        assertThrows(UnsupportedOperationException.class, snap::clear);

        cache.put("B", r);
        assertFalse(snap.containsKey("B")); // снапшот не «живой»
    }
}
