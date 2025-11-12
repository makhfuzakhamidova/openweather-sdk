package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Проверяет, что метод {@link WeatherSdk#close()} безопасен при повторных вызовах.
 * - Повторное закрытие SDK не должно вызывать исключений.
 * - После закрытия можно корректно удалить экземпляр.
 */
class SdkCloseIdempotentTest {

    /** Проверяет, что close() можно вызывать многократно без ошибок. */
    @Test
    void closeIsIdempotent() throws Exception {
        var srv = LocalStub.serverOkFixed();
        try {
            var cfg = WeatherConfig.builder("KEY-CLOSE2", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("KEY-CLOSE2", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);
            assertDoesNotThrow(sdk::close);
            assertDoesNotThrow(sdk::close); // повторный вызов не должен падать
            WeatherSdk.delete("KEY-CLOSE2");
        } finally {
            srv.stop();
        }
    }
}
