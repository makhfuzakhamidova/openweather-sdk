package com.example.openweather.poller;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.sdk.*;
import com.example.openweather.support.LocalStub;
import com.example.openweather.support.SdkTestAccess;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

 /**
  * Поллер должен корректно пропускать тик, если кэш пустой (ветка early return).
  */
public class WeatherPollerEmptyCacheTest {

    @Test
    void noCallsWhenCacheIsEmpty() throws Exception {
        AtomicInteger calls = new AtomicInteger(0);

        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                calls.incrementAndGet();
                LocalStub.respondJson(ex, 200, "{\"ok\":true}");
            } else if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 200, "[{\"name\":\"City\",\"lat\":1.0,\"lon\":2.0}]");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"nf\"}");
            }
        });

        try {
            var cfg = WeatherConfig.builder("KEY-EMPTY", WeatherMode.POLLING)
                    .pollingInterval(Duration.ofMillis(150))
                    .clientFactory(() -> new OpenWeatherClient("KEY-EMPTY", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            // НЕ прогреваем кэш вызовом getCurrentWeather — кэш пуст.
            // Даём поллеру несколько тиков.
            Thread.sleep(600);

            assertEquals(0, calls.get(), "При пустом кэше поллер не должен ходить в сеть");

            WeatherSdk.delete("KEY-EMPTY");
        } finally {
            srv.stop();
        }
    }
}
