package com.example.openweather.poller;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.sdk.*;
import com.example.openweather.support.LocalStub;
import com.example.openweather.support.SdkTestAccess;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * При свежей записи в кэше поллер не ходит в сеть (экономит квоты).
 */
public class WeatherPollerSkipFreshTest {

    @Test
    void pollerSkipsFreshEntries() throws Exception {
        AtomicInteger calls = new AtomicInteger(0);

        var srv = LocalStub.serverGeoThenWeather(ex -> {
            calls.incrementAndGet();
            LocalStub.respondJson(ex, 200, """
              {"weather":[{"main":"Clear","description":"ok"}],
               "main":{"temp":281,"feels_like":280},
               "visibility":10000,"wind":{"speed":2.0},
               "dt":1,"sys":{"sunrise":1,"sunset":2},
               "timezone":0,"name":"City"}""");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-SKIP", WeatherMode.POLLING)
                    .ttl(Duration.ofSeconds(10))
                    .pollingInterval(Duration.ofMillis(200))
                    .clientFactory(() -> new OpenWeatherClient("KEY-SKIP", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            WeatherResponse r1 = sdk.getCurrentWeather("City");
            assertEquals(1, calls.get(), "Первый вызов должен сходить в сеть");

            WeatherPoller old = SdkTestAccess.getPoller(sdk);
            if (old != null) old.close();

            WeatherPoller custom = new WeatherPoller(
                    SdkTestAccess.getClient(sdk),
                    SdkTestAccess.getCache(sdk),
                    Duration.ofMillis(200),
                    Duration.ofSeconds(2),     // окно свежести
                    Duration.ofMillis(200),
                    Duration.ofMillis(800),
                    2.0
            );
            SdkTestAccess.setPoller(sdk, custom);

            Thread.sleep(700);
            assertEquals(1, calls.get(), "Поллер не должен трогать свежую запись");

            WeatherSdk.delete("KEY-SKIP");
        } finally {
            srv.stop();
        }
    }
}
