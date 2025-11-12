package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/** Фасад SDK: кэш-хиты, DI клиента, реестр инстансов и управление поллером. */
class WeatherSdkTest {

    /** Кэш-хит: второй вызов по тому же городу не должен ходить в сеть. */
    @Test
    void cacheHitSkipsNetworkOnSecondCall() throws Exception {
        final int[] calls = {0};
        var srv = LocalStub.serverGeoThenWeather(ex -> {
            calls[0]++;
            LocalStub.respondJson(ex, 200, """
              {"weather":[{"main":"Clear","description":"ok"}],
               "main":{"temp":281,"feels_like":280},
               "visibility":10000,"wind":{"speed":2.0},
               "dt":1,"sys":{"sunrise":1,"sunset":2},
               "timezone":0,"name":"City"}""");
        });

        try {
            var cfg = WeatherConfig.builder("KEY-CACHE", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("KEY-CACHE", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            WeatherResponse a = sdk.getCurrentWeather("City");
            assertEquals(1, calls[0], "первый вызов идёт в сеть");

            WeatherResponse b = sdk.getCurrentWeather("City");
            assertEquals(1, calls[0], "второй вызов — cache HIT");
            assertEquals(a.name(), b.name());
        } finally {
            WeatherSdk.delete("KEY-CACHE");
            srv.stop();
        }
    }

    /** Реестр: для одного ключа и режима возвращается один и тот же инстанс. */
    @Test
    void registryReusesInstanceForSameMode() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFixed("""
          {"weather":[{"main":"Clear","description":"ok"}],
           "main":{"temp":281,"feels_like":280},
           "visibility":10000,"wind":{"speed":2.0},
           "dt":1,"sys":{"sunrise":1,"sunset":2},
           "timezone":0,"name":"City"}""");

        try {
            var cfg1 = WeatherConfig.builder("KEY-R", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("KEY-R", srv.baseUrl()))
                    .build();
            var cfg2 = WeatherConfig.builder("KEY-R", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("KEY-R", srv.baseUrl()))
                    .build();

            var s1 = WeatherSdk.getInstance(cfg1);
            var s2 = WeatherSdk.getInstance(cfg2);
            assertSame(s1, s2, "должен вернуться тот же инстанс");
        } finally {
            WeatherSdk.delete("KEY-R");
            srv.stop();
        }
    }

    /** Реестр: другой режим для того же API-ключа запрещён (пока инстанс не удалён). */
    @Test
    void registryRejectsDifferentModeForSameKey() throws Exception {
        var cfg1 = WeatherConfig.builder("KEY-M", WeatherMode.ON_DEMAND).build();
        var s1 = WeatherSdk.getInstance(cfg1);

        var cfg2 = WeatherConfig.builder("KEY-M", WeatherMode.POLLING).build();
        var ex = assertThrows(WeatherSdkException.class, () -> WeatherSdk.getInstance(cfg2));
        assertTrue(ex.getMessage().toLowerCase().contains("already exists"));

        WeatherSdk.delete("KEY-M");
        assertDoesNotThrow(() -> WeatherSdk.getInstance(cfg2)); // после delete разрешено
        WeatherSdk.delete("KEY-M");
    }

    /** Валидация входа: пустой город должен отклоняться. */
    @Test
    void rejectsBlankCity() throws Exception {
        var cfg = WeatherConfig.builder("K", WeatherMode.ON_DEMAND).build();
        var sdk = WeatherSdk.getInstance(cfg);
        try {
            assertThrows(WeatherSdkException.class, () -> sdk.getCurrentWeather(" "));
        } finally {
            WeatherSdk.delete("K");
        }
    }

    /** DI: если задана clientFactory, используется именно она. */
    @Test
    void clientFactoryPathIsUsed() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFixed("""
          {"weather":[{"main":"Clear","description":"ok"}],
           "main":{"temp":281}, "wind":{"speed":1.0},
           "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"FromFactory"}""");
        try {
            var cfg = WeatherConfig.builder("KEY-DI", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("K", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);
            var r = sdk.getCurrentWeather("City");
            assertEquals("FromFactory", r.name());
        } finally {
            WeatherSdk.delete("KEY-DI");
            srv.stop();
        }
    }

    /** POLLING: delete() закрывает поллер; новый getInstance выдаёт новый объект. */
    @Test
    void deleteClosesPollerInPollingMode() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFixed("""
          {"weather":[{"main":"Clear","description":"ok"}],
           "main":{"temp":281}, "wind":{"speed":1.0},
           "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"X"}""");
        try {
            var cfg = WeatherConfig.builder("PK", WeatherMode.POLLING)
                    .pollingInterval(Duration.ofMillis(200))
                    .clientFactory(() -> new OpenWeatherClient("K", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);
            assertNotNull(sdk.getCurrentWeather("X"));

            // проверим, что poller установлен
            Field f = Class.forName("com.example.openweather.sdk.WeatherSdk").getDeclaredField("poller");
            f.setAccessible(true);
            assertNotNull(f.get(sdk));

            WeatherSdk.delete("PK");

            // новый инстанс после delete()
            var sdk2 = WeatherSdk.getInstance(cfg);
            assertNotSame(sdk, sdk2);
        } finally {
            WeatherSdk.delete("PK");
            srv.stop();
        }
    }

    /** Реестр: delete() убирает экземпляр и позволяет создать новый (без выброса исключений). */
    @Test
    void deleteRemovesInstanceAndAllowsRecreate() {
        var cfg = WeatherConfig.builder("KEY_DEL", WeatherMode.ON_DEMAND).build();

        var s1 = assertDoesNotThrow(() -> WeatherSdk.getInstance(cfg));
        WeatherSdk.delete("KEY_DEL");
        var s2 = assertDoesNotThrow(() -> WeatherSdk.getInstance(cfg));

        assertNotSame(s1, s2);
        WeatherSdk.delete("KEY_DEL");
    }
}
