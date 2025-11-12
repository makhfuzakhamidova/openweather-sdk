package com.example.openweather.poller;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.sdk.WeatherConfig;
import com.example.openweather.sdk.WeatherMode;
import com.example.openweather.sdk.WeatherSdk;
import com.example.openweather.support.LocalStub;
import com.example.openweather.support.SdkTestAccess;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * При ненулевом fresh-skip окне поллер сначала пропускает обновление,
 * а после истечения окна — выполняет запрос.
 */
public class WeatherPollerFreshSkipWindowExpiresTest {

    @Test
    void skipsWhileFreshThenRefetchesAfterWindow() throws Exception {
        AtomicInteger calls = new AtomicInteger(0);

        var srv = LocalStub.serverGeoThenWeather(ex -> {
            calls.incrementAndGet();
            LocalStub.respondJson(ex, 200, """
              {"weather":[{"main":"Clear","description":"ok"}],
               "main":{"temp":281},
               "wind":{"speed":2.0},
               "dt":1,"sys":{"sunrise":1,"sunset":2},
               "timezone":0,"name":"City"}""");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-FRESH", WeatherMode.POLLING)
                    .ttl(Duration.ofSeconds(10))
                    .pollingInterval(Duration.ofMillis(100))
                    .clientFactory(() -> new OpenWeatherClient("KEY-FRESH", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            // Прогреваем кэш первым вызовом (1 сетевой вызов)
            WeatherResponse r1 = sdk.getCurrentWeather("City");
            assertEquals(1, calls.get(), "Первый вызов должен сходить в сеть");

            // Пересобираем поллер с freshSkipWindow = 300 мс
            var old = SdkTestAccess.getPoller(sdk);
            if (old != null) old.close();

            var custom = new WeatherPoller(
                    SdkTestAccess.getClient(sdk),
                    SdkTestAccess.getCache(sdk),
                    Duration.ofMillis(100),     // период тиков
                    Duration.ofMillis(300),     // окно свежести
                    Duration.ofMillis(100),
                    Duration.ofMillis(800),
                    2.0
            );
            SdkTestAccess.setPoller(sdk, custom);

            // Пока запись свежая — поллер не должен ходить в сеть
            Thread.sleep(200);
            assertEquals(1, calls.get(), "Запись свежая — поллер пропускает обновление");

            // Ждём, пока истечет окно свежести, — должен появиться новый вызов
            Thread.sleep(250); // 200 + 250 > 300 мс
            int afterWindow = calls.get();
            // допускаем, что за один-два тика будет 1 дополнительный вызов
            // (конкретная цифра зависит от таймингов тиков на CI)
            assertEquals(2, afterWindow, "После истечения окна свежести должен быть рефетч");

            WeatherSdk.delete("KEY-FRESH");
        } finally {
            srv.stop();
        }
    }
}
