package com.example.openweather.poller;

import com.example.openweather.cache.InMemoryCache;
import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Пустой снапшот кэша: {@link WeatherPoller#tick()} должен выйти сразу
 * (ветка early-return), не делая сетевых вызовов.
 */
public class WeatherPollerEmptySnapshotTest {

    @Test
    void tickReturnsEarlyWhenCacheSnapshotIsEmpty() throws Exception {
        AtomicInteger weatherCalls = new AtomicInteger(0);

        var srv = LocalStub.server(exchange -> {
            if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                weatherCalls.incrementAndGet(); // сюда вообще не должны попасть
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281},"wind":{"speed":2.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"X"}""");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var poller = new WeatherPoller(
                    new OpenWeatherClient("K", srv.baseUrl()),
                    new InMemoryCache(10, Duration.ofMinutes(10)), // пустой кэш
                    Duration.ofMillis(150),
                    Duration.ofSeconds(1),
                    Duration.ofMillis(100),
                    Duration.ofMillis(400),
                    2.0
            );

            // даём пару тиков; так как кэш пуст, вызовов быть не должно
            Thread.sleep(500);
            assertEquals(0, weatherCalls.get(), "При пустом кэше не ожидаем сетевых вызовов");

            poller.close();
        } finally {
            srv.stop();
        }
    }
}
