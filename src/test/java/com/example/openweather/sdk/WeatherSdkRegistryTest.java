package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Тесты реестра SDK: один инстанс на ключ, режимы, delete().
 */
class WeatherSdkRegistryTest {

    @AfterEach
    void cleanup() {
        WeatherSdk.delete("key1");
        WeatherSdk.delete("key2");
        WeatherSdk.delete("KEY");
        WeatherSdk.delete("KEY-RM");
        WeatherSdk.delete("KEY-SAME");
    }

    /** Один и тот же ключ и режим -> возвращается один и тот же инстанс. */
    @Test
    void oneInstancePerKey() throws Exception {
        var cfg = WeatherConfig.builder("key1", WeatherMode.ON_DEMAND).build();
        var a = WeatherSdk.getInstance(cfg);
        var b = WeatherSdk.getInstance(cfg);
        assertSame(a, b, "Same instance for same key+mode");
    }

    /** Уже создан ON_DEMAND, попытка создать POLLING с тем же ключом -> ошибка. */
    @Test
    void differentModeSameKeyShouldFail() throws Exception {
        var onDemand = WeatherConfig.builder("key1", WeatherMode.ON_DEMAND).build();
        WeatherSdk.getInstance(onDemand);
        var polling = WeatherConfig.builder("key1", WeatherMode.POLLING).build();
        var ex = assertThrows(WeatherSdkException.class, () -> WeatherSdk.getInstance(polling));
        assertTrue(ex.getMessage().contains("already exists"));
    }

    /** После delete() можно пересоздать SDK с тем же ключом, но другим режимом. */
    @Test
    void deleteAllowsRecreateWithDifferentMode() throws Exception {
        var onDemand = WeatherConfig.builder("key2", WeatherMode.ON_DEMAND).build();
        WeatherSdk.getInstance(onDemand);
        WeatherSdk.delete("key2");
        var polling = WeatherConfig.builder("key2", WeatherMode.POLLING).build();
        var sdk = WeatherSdk.getInstance(polling);
        assertEquals(WeatherMode.POLLING, sdk.mode());
    }

    /** Повторная инициализация с разным режимом для одного ключа запрещена. */
    @Test
    void sdkRejectsDifferentModeForSameApiKey() {
        var cfg1 = WeatherConfig.builder("KEY", WeatherMode.ON_DEMAND).build();
        var cfg2 = WeatherConfig.builder("KEY", WeatherMode.POLLING).build();

        assertDoesNotThrow(() -> WeatherSdk.getInstance(cfg1));
        var ex = assertThrows(WeatherSdkException.class, () -> WeatherSdk.getInstance(cfg2));
        assertTrue(ex.getMessage().toLowerCase().contains("mode"));
    }

    /** После delete() новый вызов getInstance() возвращает новый объект. */
    @Test
    void sdkDeleteRemovesInstance() {
        var cfg = WeatherConfig.builder("KEY-RM", WeatherMode.ON_DEMAND).build();
        var sdk1 = assertDoesNotThrow(() -> WeatherSdk.getInstance(cfg));
        WeatherSdk.delete("KEY-RM");
        var sdk2 = assertDoesNotThrow(() -> WeatherSdk.getInstance(cfg));
        assertNotSame(sdk1, sdk2);
    }

    /** delete() для несуществующего ключа — no-op. */
    @Test
    void deleteOnMissingKeyIsNoop() {
        assertDoesNotThrow(() -> WeatherSdk.delete("NO_SUCH_KEY"));
    }

    /** Защита от смешивания режимов для одного ключа. */
    @Test
    void sameApiKeyDifferentModeThrows() throws Exception {
        var srv = LocalStub.serverOkFixed();
        try {
            var cfg1 = WeatherConfig.builder("KEY-SAME", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("K", srv.baseUrl()))
                    .build();
            var cfg2 = WeatherConfig.builder("KEY-SAME", WeatherMode.POLLING)
                    .clientFactory(() -> new OpenWeatherClient("K", srv.baseUrl()))
                    .build();

            WeatherSdk.getInstance(cfg1);
            var ex = assertThrows(WeatherSdkException.class, () -> WeatherSdk.getInstance(cfg2));
            assertTrue(ex.getMessage().contains("already exists"));
        } finally {
            srv.stop();
            WeatherSdk.delete("KEY-SAME");
        }
    }
}
