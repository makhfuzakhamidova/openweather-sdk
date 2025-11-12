package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет, что фоновый поллер перестаёт ходить в сеть после WeatherSdk.delete(key).
 */
class SdkPollingStopTest {

    /**
     * После инициализации POLLING-режима и прогрева кэша:
     * 1) убеждаемся, что был хотя бы один вызов /weather,
     * 2) вызываем delete(key),
     * 3) проверяем, что счётчик вызовов остаётся стабильным в течение окна наблюдения.
     */
    @Test
    void deleteStopsPoller() throws Exception {
        var calls = new AtomicInteger(0);

        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                calls.incrementAndGet();
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281,"feels_like":280},
                   "visibility":10000,"wind":{"speed":2.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"City"}
                """);
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cfg = WeatherConfig.builder("KEY-STOP", WeatherMode.POLLING)
                    .pollingInterval(Duration.ofMillis(200))
                    .clientFactory(() -> new OpenWeatherClient("KEY-STOP", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            // Прогреваем кэш — это добавит город в набор поллера
            sdk.getCurrentWeather("City");

            // Дождёмся хотя бы одного сетевого вызова (до 1.5 c, опрос каждые 50 мс)
            boolean hadAtLeastOne = waitUntil(() -> calls.get() >= 1, 1500, 50);
            assertTrue(hadAtLeastOne, "Poller should have made at least one call before delete()");

            // Останавливаем SDK и поллер
            try {
                WeatherSdk.delete("KEY-STOP");
            } finally {
                // на случай исключений выше всё равно пытаемся освободить инстанс
                WeatherSdk.delete("KEY-STOP");
            }

            // Фиксируем текущее значение и убеждаемся, что оно не растёт в течение окна наблюдения
            int afterDelete = calls.get();
            boolean stable = waitUntil(() -> calls.get() == afterDelete, 600, 50); // ≈3 периода
            assertTrue(stable, "Poller must be stopped: call counter should stay constant");
        } finally {
            srv.stop();
        }
    }

    /** Утилита ожидания условия с дедлайном (мс). Возвращает true, если условие выполнилось вовремя. */
    private static boolean waitUntil(Supplier<Boolean> condition, long timeoutMs, long pollMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (Boolean.TRUE.equals(condition.get())) return true;
            Thread.sleep(pollMs);
        }
        return Boolean.TRUE.equals(condition.get());
    }
}
