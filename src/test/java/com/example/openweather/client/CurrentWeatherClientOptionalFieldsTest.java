package com.example.openweather.client;

import com.example.openweather.model.WeatherResponse;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Тесты обработки опциональных полей в ответе текущей погоды.
 * Проверяет, что отсутствующие поля корректно маппятся в null
 * (description, feels_like) без сбоев парсинга.
 */
class CurrentWeatherClientOptionalFieldsTest {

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

    /** Отсутствие feels_like и description должно приводить к null в DTO. */
    @Test
    void missingFeelsLikeAndDescriptionYieldNulls() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 200, """
                  {"weather":[{"main":"Clouds"}],
                   "main":{"temp":280},
                   "wind":{"speed":1.2},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"X"}
                """);
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"nf\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", exec());
            WeatherResponse r = cw.fetchByCoords(0, 0, "X", "standard", "en");

            assertEquals("Clouds", r.weather().main());
            assertNull(r.weather().description(), "description должен быть null при отсутствии");
            assertNotNull(r.temperature().temp());
            assertNull(r.temperature().feels_like(), "feels_like должен быть null при отсутствии");
            assertEquals("X", r.name());
        } finally {
            srv.stop();
        }
    }
}
