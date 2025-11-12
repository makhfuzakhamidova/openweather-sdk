package com.example.openweather.client;

import com.example.openweather.error.*;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Сквозные проверки фасада (цепочка geo → weather) и маппинг ошибок.
 */
public class OpenWeatherClientTest {

    /** Пустой результат геокодинга → CityNotFoundException. */
    @Test
    void geoEmptyResultsCityNotFound() throws Exception {
        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, "[]");
            } else if ("/data/2.5/weather".equals(path)) {
                LocalStub.respondJson(exchange, 200, "{}"); // не дойдём
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var client = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(CityNotFoundException.class, () -> client.fetchByCity("Nowhere"));
        } finally { srv.stop(); }
    }

    /** 401 на шаге weather → InvalidApiKeyException. */
    @Test
    void weather401InvalidApiKey() throws Exception {
        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [{"name":"City","lat":1.0,"lon":2.0}]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                LocalStub.respondJson(exchange, 401, "{\"cod\":401,\"message\":\"Invalid API key\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var client = new OpenWeatherClient("BAD", srv.baseUrl());
            assertThrows(InvalidApiKeyException.class, () -> client.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** 429 на шаге weather → RateLimitedException. */
    @Test
    void weather429RateLimited() throws Exception {
        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [{"name":"City","lat":1.0,"lon":2.0}]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                LocalStub.respondJson(exchange, 429, "{\"cod\":429,\"message\":\"Too Many Requests\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var client = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(RateLimitedException.class, () -> client.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** Некорректный JSON геокодинга → ParsingException. */
    @Test
    void geoMalformedJsonParsingException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, "{bad json");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var client = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(ParsingException.class, () -> client.fetchByCity("Paris"));
        } finally { srv.stop(); }
    }

    /** Некорректный JSON погоды → ParsingException. */
    @Test
    void weatherMalformedJsonParsingException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  [{"name":"City","lat":1.0,"lon":2.0}]
                """);
            } else if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, "{bad json");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var client = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(ParsingException.class, () -> client.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** 5xx на шаге weather → HttpErrorException (с кодом). */
    @Test
    void weather5xxHttpErrorException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  [{"name":"City","lat":1.0,"lon":2.0}]
                """);
            } else if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 502, "{\"message\":\"Bad Gateway\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var client = new OpenWeatherClient("K", srv.baseUrl());
            HttpErrorException ex = assertThrows(HttpErrorException.class, () -> client.fetchByCity("City"));
            assertEquals(502, ex.statusCode());
        } finally { srv.stop(); }
    }

    /** Разрыв соединения на weather после ретраев → NetworkException. */
    @Test
    void networkFailureAfterRetriesNetworkException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [{"name":"City","lat":1.0,"lon":2.0}]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                try { exchange.getResponseBody().close(); } catch (Exception ignored) {}
                exchange.close();
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var client = new OpenWeatherClient(
                    "K", srv.baseUrl(),
                    Duration.ofMillis(200),
                    1,
                    Duration.ofMillis(10),
                    Duration.ofMillis(30),
                    2.0,
                    false,
                    "Test-UA"
            );
            assertThrows(NetworkException.class, () -> client.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** Счастливый путь: корректный geo → корректный weather. */
    @Test
    void happyPath() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  [{"name":"City","lat":10.0,"lon":20.0}]
                """);
            } else if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clouds","description":"ok"}],
                   "main":{"temp":280,"feels_like":279},
                   "visibility":10000,
                   "wind":{"speed":1.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"City"}
                """);
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var client = new OpenWeatherClient("K", srv.baseUrl());
            var r = client.fetchByCity("City");
            assertEquals("Clouds", r.weather().main());
            assertEquals("ok", r.weather().description());
            assertEquals("City", r.name());
        } finally { srv.stop(); }
    }
}
