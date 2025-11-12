package com.example.openweather.client;

import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет дефолтные значения параметров клиента (units/lang) и валидацию ключа.
 */
class OpenWeatherClientDefaultsTest {

    /** Проверяем, что при передаче null для units/lang подставляются standard/en. */
    @Test
    void defaultUnitsAndLangAppliedWhenNullsPassed() throws Exception {
        final StringBuilder q = new StringBuilder();

        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]""");
            } else if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                q.append(exchange.getRequestURI().getQuery());
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281,"feels_like":280},
                   "visibility":10000,"wind":{"speed":2.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"City"}""");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cli = new OpenWeatherClient(
                    "K", srv.baseUrl(),
                    Duration.ofSeconds(1), 0,
                    Duration.ofMillis(1), Duration.ofMillis(1),
                    1.0, false, "UA",
                    null, null // <- ожидание: standard/en
            );
            cli.fetchByCity("City");
            assertTrue(q.toString().contains("units=standard"), q.toString());
            assertTrue(q.toString().contains("lang=en"), q.toString());
        } finally { srv.stop(); }
    }

    /** Проверяем, что пустые строки для units/lang также сваливаются в standard/en. */
    @Test
    void defaultUnitsAndLangAppliedWhenBlank() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  [{"name":"City","lat":1.0,"lon":2.0}]
                """);
            } else if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                var q = exchange.getRequestURI().getQuery();
                assertTrue(q.contains("units=standard"), q);
                assertTrue(q.contains("lang=en"), q);
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281,"feels_like":280},"wind":{"speed":1.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"City"}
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
                    1.0, false, "UA",
                    "", "" // <- ожидание: standard/en
            );
            assertNotNull(cli.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** Проверяем валидацию ключа API. */
    @Test
    void rejectsBlankApiKey() {
        assertThrows(IllegalArgumentException.class, () ->
                new OpenWeatherClient("  ", "http://localhost",
                        Duration.ofSeconds(1), 0,
                        Duration.ofMillis(1), Duration.ofMillis(1),
                        1.0, false, "UA", "standard", "en"));
    }
}
