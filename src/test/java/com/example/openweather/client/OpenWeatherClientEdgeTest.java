package com.example.openweather.client;

import com.example.openweather.error.ParsingException;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Крайние случаи поведения фасада, не покрытые остальными тестами.
 */
class OpenWeatherClientEdgeTest {

    /** Если в weather.name нет значения, берём имя из геокодинга. */
    @Test
    void usesGeoNameWhenWeatherNameMissing() throws Exception {
        var srv = LocalStub.server(exchange -> {
            var path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [{"name":"GeoCity","lat":1.0,"lon":2.0}]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                // name отсутствует — должен подставиться GeoCity
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281,"feels_like":280},
                   "wind":{"speed":1.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0}
                """);
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cli = new OpenWeatherClient(
                    "K", srv.baseUrl(),
                    Duration.ofSeconds(1), 0,
                    Duration.ofMillis(1), Duration.ofMillis(1),
                    1.0, false, "UA", "standard", "en");
            var r = cli.fetchByCity("City");
            assertEquals("GeoCity", r.name());
        } finally { srv.stop(); }
    }

    /** Некорректный JSON геокодинга должен давать ParsingException на шаге geo. */
    @Test
    void geoParsingBadJsonYieldsParsingException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, "{bad json");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var cli = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(ParsingException.class, () -> cli.fetchByCity("City"));
        } finally { srv.stop(); }
    }
}
