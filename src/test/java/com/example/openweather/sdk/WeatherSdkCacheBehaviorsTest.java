package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Кэш SDK: проверки TTL-протухания и LRU-вытеснения. */
class WeatherSdkCacheBehaviorsTest {

    /** TTL: после истечения срока кэш обязан сделать повторный сетевой запрос. */
    @Test
    void ttlExpiryTriggersRefetch() throws Exception {
        AtomicInteger calls = new AtomicInteger(0);
        var srv = LocalStub.serverGeoThenWeather(ex -> {
            calls.incrementAndGet();
            LocalStub.respondJson(ex, 200, """
              {"weather":[{"main":"Clear","description":"ok"}],
               "main":{"temp":281},"wind":{"speed":1.0},
               "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"X"}""");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-TTL", WeatherMode.ON_DEMAND)
                    .ttl(Duration.ofMillis(150))
                    .clientFactory(() -> new OpenWeatherClient("KEY-TTL", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            WeatherResponse a = sdk.getCurrentWeather("X");
            assertEquals(1, calls.get(), "первый вызов идёт в сеть");

            Thread.sleep(250); // TTL истёк

            WeatherResponse b = sdk.getCurrentWeather("X");
            assertEquals(2, calls.get(), "после TTL должен быть повторный запрос");
            assertEquals(a.name(), b.name());
        } finally {
            WeatherSdk.delete("KEY-TTL");
            srv.stop();
        }
    }

    /** LRU: при переполнении ёмкости вытесняется наименее недавно использованный ключ. */
    @Test
    void lruEvictsLeastRecentlyUsed() throws Exception {
        AtomicInteger calls = new AtomicInteger(0);
        var srv = LocalStub.serverGeoThenWeather(ex -> {
            calls.incrementAndGet();
            LocalStub.respondJson(ex, 200, """
              {"weather":[{"main":"Clear","description":"ok"}],
               "main":{"temp":281},"wind":{"speed":1.0},
               "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"X"}""");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-LRU", WeatherMode.ON_DEMAND)
                    .maxCities(2)
                    .clientFactory(() -> new OpenWeatherClient("KEY-LRU", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            sdk.getCurrentWeather("A"); // 1
            sdk.getCurrentWeather("B"); // 2
            assertEquals(2, calls.get());

            sdk.getCurrentWeather("C"); // 3, вытеснит A
            assertEquals(3, calls.get());

            sdk.getCurrentWeather("A"); // 4, если A вытеснен
            assertEquals(4, calls.get(), "A должен быть вытеснен и заново запрошен");
        } finally {
            WeatherSdk.delete("KEY-LRU");
            srv.stop();
        }
    }
}
