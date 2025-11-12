package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Жизненный цикл поллера: поток создаётся и корректно останавливается после delete().
 */
class WeatherSdkPollerLifecycleTest {

    /** POLLING создаёт поток с префиксом "weather-poller", после delete() поток исчезает. */
    @Test
    void pollerStopsAfterDelete() throws Exception {
        var srv = LocalStub.serverOkFixed();
        try {
            var cfg = WeatherConfig.builder("KEY-POLL", WeatherMode.POLLING)
                    .clientFactory(() -> new OpenWeatherClient("K", srv.baseUrl()))
                    .pollingInterval(Duration.ofMillis(300))
                    .build();

            WeatherSdk.getInstance(cfg);

            // Дадим планировщику стартовать и сделать хотя бы один тик
            Thread.sleep(650);

            long before = countPollerThreads();
            assertTrue(before >= 1, "poller thread should exist");

            WeatherSdk.delete("KEY-POLL");

            // Дадим корректно завершиться
            Thread.sleep(650);

            long after = countPollerThreads();
            assertEquals(0, after, "poller thread should stop");
        } finally {
            srv.stop();
        }
    }

    private static long countPollerThreads() {
        return Thread.getAllStackTraces()
                .keySet()
                .stream()
                .filter(Thread::isAlive)
                .filter(t -> t.getName().startsWith("weather-poller"))
                .count();
    }
}
