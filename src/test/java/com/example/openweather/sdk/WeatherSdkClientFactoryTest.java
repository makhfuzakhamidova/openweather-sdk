package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.error.InvalidApiKeyException;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверки DI-хука clientFactory: подмена клиента и прокидывание ошибок.
 */
class WeatherSdkClientFactoryTest {

    /** clientFactory используется и реально влияет на источники данных. */
    @Test
    void clientFactoryIsUsed() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFixed("""
                {"weather":[{"main":"Clouds","description":"ok"}],
                 "main":{"temp":280,"feels_like":279},"visibility":10000,
                 "wind":{"speed":1.0},"dt":1,"sys":{"sunrise":1,"sunset":2},
                 "timezone":0,"name":"FromFactory"}""");
        try {
            var cfg = WeatherConfig.builder("KEY-DI", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("K", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);
            var r = sdk.getCurrentWeather("City");
            assertEquals("FromFactory", r.name());
        } finally {
            srv.stop();
            WeatherSdk.delete("KEY-DI");
        }
    }

    /** Ошибка от клиента (401) прокидывается наружу как типизированное исключение. */
    @Test
    void getCurrentWeatherPropagatesClientError() throws Exception {
        var srv = LocalStub.server(401, "{\"message\":\"bad key\"}");
        try {
            var cfg = WeatherConfig.builder("KEY-ERR", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("K", srv.baseUrl()))
                    .build();
            var sdk = WeatherSdk.getInstance(cfg);

            var ex = assertThrows(InvalidApiKeyException.class, () -> sdk.getCurrentWeather("City"));
            assertTrue(ex.getMessage().toLowerCase().contains("bad key"));
        } finally {
            srv.stop();
            WeatherSdk.delete("KEY-ERR");
        }
    }
}
