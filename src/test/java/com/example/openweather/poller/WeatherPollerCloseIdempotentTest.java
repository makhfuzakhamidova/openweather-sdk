package com.example.openweather.poller;

import com.example.openweather.cache.InMemoryCache;
import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Тесты жизненного цикла поллера:
 * - повторный {@code close()} не приводит к ошибкам (идемпотентность);
 * - после {@code close()} планировщик перестаёт выполнять тики.
 */
public class WeatherPollerCloseIdempotentTest {

    /**
     * Повторный {@code close()} не должен бросать исключения.
     */
    @Test
    void closeIsIdempotent() throws Exception {
        var srv = LocalStub.serverOkFixed();
        try {
            var poller = new WeatherPoller(
                    new OpenWeatherClient("K", srv.baseUrl()),
                    new InMemoryCache(10, Duration.ofMinutes(10)),
                    Duration.ofMillis(200),
                    Duration.ofSeconds(1),
                    Duration.ofMillis(100),
                    Duration.ofMillis(400),
                    2.0
            );

            assertDoesNotThrow(poller::close);
            // повторный вызов также безопасен
            assertDoesNotThrow(poller::close);
        } finally {
            srv.stop();
        }
    }

    /**
     * После {@code close()} выполнение тиков планировщика прекращается:
     * счётчик сетевых вызовов не растёт.
     */
    @Test
    void closeStopsSchedulerExecution() throws Exception {
        AtomicInteger calls = new AtomicInteger(0);

        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":55.75,"lon":37.61} ]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                calls.incrementAndGet();
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281},"wind":{"speed":2.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"City"}""");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            // Кэш с одной «известной» записью, чтобы поллер начал её опрашивать
            var cache = new InMemoryCache(10, Duration.ofMinutes(10));
            cache.put("city", new WeatherResponse(
                    new WeatherResponse.Weather("Clear", "ok"),
                    new WeatherResponse.Temperature(281.0, 280.0),
                    10_000,
                    new WeatherResponse.Wind(2.0),
                    1L,
                    new WeatherResponse.Sys(1L, 2L),
                    0,
                    "City"
            ));

            var client = new OpenWeatherClient("K", srv.baseUrl());

            // Период короткий, freshSkipWindow = 0 — чтобы тики точно шли
            var poller = new WeatherPoller(
                    client,
                    cache,
                    Duration.ofMillis(150),
                    Duration.ZERO,                // не пропускать «свежие» записи
                    Duration.ofMillis(50),
                    Duration.ofMillis(400),
                    2.0
            );

            // Даём поллеру сделать хотя бы один вызов
            Thread.sleep(350);
            int beforeClose = calls.get();
            assertTrue(beforeClose >= 1, "poller должен успеть сходить в сеть хотя бы раз");

            // Закрываем и убеждаемся, что счётчик больше не растёт
            poller.close();
            Thread.sleep(400);
            int afterClose = calls.get();
            assertEquals(beforeClose, afterClose, "после close() тики планировщика должны прекратиться");
        } finally {
            srv.stop();
        }
    }
}
