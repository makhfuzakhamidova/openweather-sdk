package com.example.openweather.integration;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.sdk.WeatherConfig;
import com.example.openweather.sdk.WeatherMode;
import com.example.openweather.sdk.WeatherSdk;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Проверка, что после истечения TTL SDK действительно идёт в сеть и приносит новые данные.
 */
public class SdkCacheTtlIntegrationTest {

    @Test
    @Tag("integration")
    void afterTtlExpiryFreshDataIsFetched() throws Exception {
        var seq = new AtomicInteger(0);

        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                double speed = (seq.getAndIncrement() == 0) ? 1.0 : 3.5;
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clouds","description":"ok"}],
                   "main":{"temp":280,"feels_like":279},
                   "visibility":10000,"wind":{"speed":%s},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"X"}
                """.formatted(speed));
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cfg = WeatherConfig.builder("KEY-TTL", WeatherMode.ON_DEMAND)
                    .ttl(Duration.ofMillis(500))
                    .clientFactory(() -> new OpenWeatherClient("KEY-TTL", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            var first = sdk.getCurrentWeather("City");
            assertEquals(1.0, first.wind().speed(), 1e-6);

            Thread.sleep(600); // TTL истёк

            var after = sdk.getCurrentWeather("City");
            assertEquals(3.5, after.wind().speed(), 1e-6);

            WeatherSdk.delete("KEY-TTL");
        } finally {
            srv.stop();
        }
    }
}
