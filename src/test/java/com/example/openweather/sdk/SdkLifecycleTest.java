package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Жизненный цикл SDK:
 * - повторная инициализация после delete();
 * - конфликт модов для одного и того же apiKey;
 * - корректная остановка поллера через close().
 */
class SdkLifecycleTest {

    /**
     * После {@link WeatherSdk#delete(String)} новый вызов {@link WeatherSdk#getInstance(WeatherConfig)}
     * должен вернуть новый объект.
     */
    @Test
    void sdkDeleteReleasesInstanceAndAllowsReinit() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFixed("""
          {"weather":[{"main":"Clear","description":"ok"}],
           "main":{"temp":281,"feels_like":280},"visibility":10000,
           "wind":{"speed":2.0},"dt":1,"sys":{"sunrise":1,"sunset":2},
           "timezone":0,"name":"X"}""");

        try {
            var cfg = WeatherConfig.builder("KEY", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("KEY", srv.baseUrl()))
                    .build();

            var s1 = WeatherSdk.getInstance(cfg);
            WeatherSdk.delete("KEY");
            var s2 = WeatherSdk.getInstance(cfg);

            assertNotSame(s1, s2, "После delete() должен создаваться новый инстанс");
            WeatherSdk.delete("KEY");
        } finally {
            srv.stop();
        }
    }

    /**
     * Для одного и того же apiKey нельзя одновременно создать ON_DEMAND и POLLING —
     * второй вызов обязан завершиться ошибкой.
     */
    @Test
    void sameApiKeyDifferentModeThrows() throws Exception {
        var cfg1 = WeatherConfig.builder("M", WeatherMode.ON_DEMAND).build();
        var cfg2 = WeatherConfig.builder("M", WeatherMode.POLLING).build();

        WeatherSdk.getInstance(cfg1);
        var ex = assertThrows(WeatherSdkException.class, () -> WeatherSdk.getInstance(cfg2));
        assertTrue(ex.getMessage().toLowerCase().contains("mode"));

        WeatherSdk.delete("M");
    }

    /**
     * В режиме POLLING вызов {@link WeatherSdk#close()} должен корректно останавливать поллер
     * и не бросать исключений.
     */
    @Test
    void sdkCloseStopsPollerWithoutErrors() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFixed("""
          {"weather":[{"main":"Clear","description":"ok"}],
           "main":{"temp":281,"feels_like":280},"visibility":10000,
           "wind":{"speed":2.0},"dt":1,"sys":{"sunrise":1,"sunset":2},
           "timezone":0,"name":"X"}""");

        try {
            var cfg = WeatherConfig.builder("P", WeatherMode.POLLING)
                    .pollingInterval(java.time.Duration.ofMillis(200))
                    .clientFactory(() -> new OpenWeatherClient("P", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            // Небольшую паузу даём только для старта планировщика.
            Thread.sleep(300);

            assertDoesNotThrow(sdk::close);
            WeatherSdk.delete("P");
        } finally {
            srv.stop();
        }
    }
}
