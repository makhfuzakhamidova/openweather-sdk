package com.example.openweather.poller;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.sdk.WeatherConfig;
import com.example.openweather.sdk.WeatherMode;
import com.example.openweather.sdk.WeatherSdk;
import com.example.openweather.support.LocalStub;
import com.example.openweather.support.SdkTestAccess;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет работу бэкоффа в поллере:
 *  - при повторных ошибках частота запросов снижается;
 *  - при 401 ошибке (Invalid API key) используется «длинный» бэкофф.
 */
public class WeatherPollerBackoffTest {

    /**
     * При повторных ошибках по городу бэкофф ограничивает частоту запросов.
     */
    @Test
    void backoffLimitsRequestRateOnFailingCity() throws Exception {
        AtomicInteger calls = new AtomicInteger(0);

        var srv = LocalStub.serverGeoThenWeather(ex -> {
            calls.incrementAndGet();
            LocalStub.respondJson(ex, 500, "{\"message\":\"fail\"}");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-BO", WeatherMode.POLLING)
                    .ttl(Duration.ofSeconds(5))
                    .pollingInterval(Duration.ofMillis(100))
                    .clientFactory(() -> new OpenWeatherClient("KEY-BO", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            // Первая попытка завершится исключением, город добавится в кэш.
            assertThrows(WeatherSdkException.class, () -> sdk.getCurrentWeather("City"));

            // Подменяем поллер с кастомными параметрами backoff.
            WeatherPoller old = SdkTestAccess.getPoller(sdk);
            if (old != null) old.close();

            WeatherPoller custom = new WeatherPoller(
                    SdkTestAccess.getClient(sdk),
                    SdkTestAccess.getCache(sdk),
                    Duration.ofMillis(100),
                    Duration.ZERO,
                    Duration.ofMillis(100),
                    Duration.ofMillis(800),
                    2.0
            );
            SdkTestAccess.setPoller(sdk, custom);

            Thread.sleep(1200);

            assertTrue(calls.get() <= 5,
                    "Ожидали ограничение частоты запросов, но было " + calls.get());

            WeatherSdk.delete("KEY-BO");
        } finally {
            srv.stop();
        }
    }

    /**
     * 401 должен переводиться в «длинный» бэкофф (longBackoff=true):
     * частота запросов заметно ниже, чем при обычных ошибках.
     */
    @Test
    void http401TriggersLongBackoff() throws Exception {
        AtomicInteger calls = new AtomicInteger(0);

        var srv = LocalStub.serverGeoThenWeather(ex -> {
            calls.incrementAndGet();
            LocalStub.respondJson(ex, 401, "{\"message\":\"Invalid API key\"}");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-401", WeatherMode.POLLING)
                    .pollingInterval(Duration.ofMillis(100))
                    .clientFactory(() -> new OpenWeatherClient("KEY-401", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            // Прогреваем кэш, чтобы город попал под поллинг.
            try {
                sdk.getCurrentWeather("City");
            } catch (Exception ignored) {}

            // Подменяем поллер с параметрами, подчёркивающими «длинный» бэкофф.
            var old = SdkTestAccess.getPoller(sdk);
            if (old != null) old.close();

            var custom = new WeatherPoller(
                    SdkTestAccess.getClient(sdk),
                    SdkTestAccess.getCache(sdk),
                    Duration.ofMillis(100),       // частые тики
                    Duration.ZERO,
                    Duration.ofMillis(50),        // короткий backoff для обычных ошибок
                    Duration.ofMillis(500),       // база для longBackoff
                    2.0
            );
            SdkTestAccess.setPoller(sdk, custom);

            // За ~1.2 сек при длинном бэкоффе должно быть не более 2 вызовов.
            Thread.sleep(1200);
            assertTrue(calls.get() <= 2,
                    "Ожидали редкие вызовы при 401, но было " + calls.get());

            WeatherSdk.delete("KEY-401");
        } finally {
            srv.stop();
        }
    }
}
