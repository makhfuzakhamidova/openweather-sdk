package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет нормализацию ключа города в кэше:
 * - разные варианты регистра и пробелов должны кэшироваться под одним ключом
 * - повторные вызовы не должны бить сеть
 */
class WeatherSdkCacheKeyNormalizationTest {

    @Test
    void sameCityWithDifferentCasingAndSpacesHitsCacheOnce() throws Exception {
        final int[] weatherCalls = {0};

        // Стаб: геокодинг всегда фиксирован, подсчитываем вызовы погоды
        var srv = LocalStub.serverGeoThenWeather(ex -> {
            weatherCalls[0]++;
            LocalStub.respondJson(ex, 200, """
              {"weather":[{"main":"Clear","description":"ok"}],
               "main":{"temp":281,"feels_like":280},
               "visibility":10000,"wind":{"speed":2.0},
               "dt":1,"sys":{"sunrise":1,"sunset":2},
               "timezone":0,"name":"Moscow"}""");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-NORM", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("KEY-NORM", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            WeatherResponse a = sdk.getCurrentWeather("  Moscow ");
            assertEquals(1, weatherCalls[0], "first call must hit network");

            WeatherResponse b = sdk.getCurrentWeather("moscow");
            assertEquals(1, weatherCalls[0], "second call must be cache HIT");

            WeatherResponse c = sdk.getCurrentWeather("MOSCOW");
            assertEquals(1, weatherCalls[0], "third call must be cache HIT");

            WeatherResponse d = sdk.getCurrentWeather("moscow   "); // хвостовые пробелы
            assertEquals(1, weatherCalls[0], "fourth call must be cache HIT");

            assertEquals(a.name(), b.name());
            assertEquals(b.name(), c.name());
            assertEquals(c.name(), d.name());

            WeatherSdk.delete("KEY-NORM");
        } finally {
            srv.stop();
        }
    }

    @Test
    void internalSpacesAreCollapsedForKey() throws Exception {
        final int[] weatherCalls = {0};

        var srv = LocalStub.serverGeoThenWeather(ex -> {
            weatherCalls[0]++;
            LocalStub.respondJson(ex, 200, """
              {"weather":[{"main":"Clouds","description":"ok"}],
               "main":{"temp":280},"wind":{"speed":1.0},
               "dt":1,"sys":{"sunrise":1,"sunset":2},
               "timezone":0,"name":"New York"}""");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-NORM2", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("KEY-NORM2", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            WeatherResponse a = sdk.getCurrentWeather("New    York");
            assertEquals(1, weatherCalls[0]);

            WeatherResponse b = sdk.getCurrentWeather("  new york ");
            assertEquals(1, weatherCalls[0], "should be cache HIT due to collapsed spaces + lowerCase");

            assertEquals("New York", a.name());
            assertEquals(a.name(), b.name());

            WeatherSdk.delete("KEY-NORM2");
        } finally {
            srv.stop();
        }
    }
}
