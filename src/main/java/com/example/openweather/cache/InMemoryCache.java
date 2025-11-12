package com.example.openweather.cache;

import com.example.openweather.model.WeatherResponse;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Реализация кеша погоды в памяти.
 * Особенности:
 *  - LRU (удаляет самый старый, если > maxCities)
 *  - TTL (данные считаются актуальными только ограниченное время)
 *  - потокобезопасная работа с Map
 */

public final class InMemoryCache implements WeatherCache {
    private final int maxSize;
    private final Duration ttl;

    private final Map<String, Entry> lru = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) { return size() > maxSize; }
    });

    public InMemoryCache(int maxSize, Duration ttl) {
        this.maxSize = maxSize;
        this.ttl = ttl;
    }

    @Override
    public Optional<Entry> get(String city) {
        Entry e;
        synchronized (lru) { e = lru.get(city); }
        if (e == null) return Optional.empty();
        if (Instant.now().isAfter(e.updatedAt().plus(ttl))) return Optional.empty();
        return Optional.of(e);
    }

    @Override
    public void put(String city, WeatherResponse response) {
        synchronized (lru) { lru.put(city, new Entry(response, Instant.now())); }
    }

    @Override
    public Map<String, Entry> snapshot() {
        synchronized (lru) { return Map.copyOf(lru); }
    }
}