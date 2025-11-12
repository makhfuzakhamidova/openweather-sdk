package com.example.openweather.cache;

import com.example.openweather.model.WeatherResponse;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Интерфейс кеша погоды.
 * Позволяет:
 * - получить закешированный город (если не устарел)
 * - положить новое значение
 * - получить snapshot для Poller
 * - получить множество ключей (keys) для Poller
 */
public interface WeatherCache {
    Optional<Entry> get(String city);

    void put(String city, WeatherResponse response);

    Map<String, Entry> snapshot();

    /**
     * Упрощённый доступ к множеству ключей (используется Poller).
     */
    default Set<String> keys() {
        return snapshot().keySet();
    }

    record Entry(WeatherResponse response, Instant updatedAt) {
    }
}
