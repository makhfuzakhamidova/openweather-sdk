package com.example.openweather.client;

import com.example.openweather.model.WeatherResponse;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Тесты подстановки fallback-имени города, когда поле name отсутствует в ответе.
 * CurrentWeatherClient обязан возвращать переданное "display name" из геокодинга/входа.
 */
class CurrentWeatherClientNameFallbackTest {

    private static HttpExecutor exec() {
        return new HttpExecutor(
                Duration.ofMillis(200),
                0,
                Duration.ofMillis(10),
                Duration.ofMillis(30),
                2.0,
                false,
                "Test-UA"
        );
    }

    /** При отсутствии name в JSON клиент должен вернуть переданный fallback. */
    @Test
    void usesProvidedFallbackNameWhenResponseNameMissing() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                // name отсутствует — должен быть использован fallback
                LocalStub.respondJson(ex, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281},"wind":{"speed":1.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0}
                """);
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"nf\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", exec());
            WeatherResponse r = cw.fetchByCoords(10.0, 20.0, "Fallback-City", "standard", "en");
            assertEquals("Fallback-City", r.name(), "Ожидали использование fallback имени города");
            assertEquals("Clear", r.weather().main());
        } finally {
            srv.stop();
        }
    }
}
