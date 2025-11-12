package com.example.openweather.poller;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.sdk.WeatherConfig;
import com.example.openweather.sdk.WeatherMode;
import com.example.openweather.sdk.WeatherSdk;
import com.example.openweather.support.LocalStub;
import com.example.openweather.support.SdkTestAccess;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Поллинг обновляет кеш без явного запроса.
 */
public class PollingBehaviorTest {

    @Test
    void pollingRefreshesCache() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFlaky(i -> {
            double speed = (i == 0) ? 1.0 : 3.5;
            return """
                    {"weather":[{"main":"Clouds","description":"ok"}],
                     "main":{"temp":280,"feels_like":279},"visibility":10000,
                     "wind":{"speed":%s},"dt":1,"sys":{"sunrise":1,"sunset":2},
                     "timezone":0,"name":"X"}""".formatted(speed);
        });

        try {
            var cfg = WeatherConfig.builder("K", WeatherMode.POLLING).ttl(Duration.ofMinutes(10)).pollingInterval(Duration.ofSeconds(1)).build();

            var sdk = WeatherSdk.getInstance(cfg);

            // подменяем клиента стаба
            SdkTestAccess.setClient(sdk, new OpenWeatherClient("K", srv.baseUrl()));

            // пересоздаём поллер без fresh-skip
            WeatherPoller old = SdkTestAccess.getPoller(sdk);
            if (old != null) old.close();

            WeatherPoller custom = new WeatherPoller(SdkTestAccess.getClient(sdk), SdkTestAccess.getCache(sdk), Duration.ofSeconds(1), Duration.ZERO,                 // отключаем fresh-skip
                    cfg.pollerBackoffInitial(), cfg.pollerBackoffMax(), cfg.pollerBackoffMultiplier());
            SdkTestAccess.setPoller(sdk, custom);

            var first = sdk.getCurrentWeather("City");
            assertEquals(1.0, first.wind().speed());

            Thread.sleep(2500);

            var after = sdk.getCurrentWeather("City");
            assertEquals(3.5, after.wind().speed());

            WeatherSdk.delete("K");
        } finally {
            srv.stop();
        }
    }

    @Test
    void sdkCloseStopsPollerAndDoesNotThrow() throws Exception {
        var srv = LocalStub.serverOkFixed();
        try {
            var cfg = WeatherConfig.builder("KEY-CLOSE", WeatherMode.POLLING).pollingInterval(Duration.ofMillis(100)).clientFactory(() -> new OpenWeatherClient("K", srv.baseUrl())).build();

            var sdk = WeatherSdk.getInstance(cfg);
            assertDoesNotThrow(sdk::close);
        } finally {
            srv.stop();
        }
    }
}
