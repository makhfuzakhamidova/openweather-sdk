package com.example.openweather.poller;

import com.example.openweather.cache.WeatherCache;
import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.sdk.*;
import com.example.openweather.support.LocalStub;
import com.example.openweather.support.SdkTestAccess;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * После серии ошибок поллер «отпрыгивает» и обновляет кеш успешным ответом.
 */
public class WeatherPollerRecoveryTest {

    @Test
    void recoversAndUpdatesCacheAfterFailures() throws Exception {
        AtomicInteger seq = new AtomicInteger(0);

        var srv = LocalStub.serverGeoThenWeather(ex -> {
            int n = seq.getAndIncrement();
            if (n < 3) {
                LocalStub.respondJson(ex, 500, "{\"message\":\"temporary\"}");
            } else {
                LocalStub.respondJson(ex, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281},"wind":{"speed":3.5},
                   "dt":2,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"City"}""");
            }
        });

        try {
            var cfg = WeatherConfig.builder("KEY-REC", WeatherMode.POLLING)
                    .ttl(Duration.ofSeconds(5))
                    .pollingInterval(Duration.ofMillis(150))
                    .clientFactory(() -> new OpenWeatherClient("KEY-REC", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            assertThrows(WeatherSdkException.class, () -> sdk.getCurrentWeather("City"));

            WeatherPoller old = SdkTestAccess.getPoller(sdk);
            if (old != null) old.close();

            WeatherPoller custom = new WeatherPoller(
                    SdkTestAccess.getClient(sdk),
                    SdkTestAccess.getCache(sdk),
                    Duration.ofMillis(150),
                    Duration.ofSeconds(1),
                    Duration.ofMillis(100),
                    Duration.ofMillis(400),
                    2.0
            );
            SdkTestAccess.setPoller(sdk, custom);

            double wind = Double.NaN;
            long deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                WeatherResponse cur = null;
                try {
                    cur = sdk.getCurrentWeather("City");
                } catch (WeatherSdkException ignored) {}
                if (cur != null && cur.wind() != null && cur.wind().speed() != null) {
                    wind = cur.wind().speed();
                    if (Math.abs(wind - 3.5) < 1e-9) break;
                }
                Thread.sleep(100);
            }

            assertEquals(3.5, wind, 1e-6, "Поллер должен обновить кэш");

            WeatherSdk.delete("KEY-REC");
        } finally {
            srv.stop();
        }
    }
}
