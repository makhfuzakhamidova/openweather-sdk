package com.example.openweather.client;

import com.example.openweather.error.CityNotFoundException;
import com.example.openweather.error.HttpErrorException;
import com.example.openweather.error.InvalidApiKeyException;
import com.example.openweather.error.NetworkException;
import com.example.openweather.error.ParsingException;
import com.example.openweather.error.RateLimitedException;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет ключевые ветки CurrentWeatherClient:
 * - маппинг статусов (401/404/429/5xx)
 * - разбор тела ответа и happy-path
 * - дефолты units/lang
 * - сетевые сбои и границы ретраев.
 */
class CurrentWeatherClientTest {

    private static HttpExecutor execWithRetries(int retries) {
        return new HttpExecutor(
                Duration.ofMillis(200),
                retries,
                Duration.ofMillis(10),
                Duration.ofMillis(30),
                2.0,
                false,
                "Test-UA"
        );
    }

    private static HttpExecutor exec() {
        return execWithRetries(0);
    }

    /** 401 → InvalidApiKeyException. */
    @Test
    void http401InvalidApiKey() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 401, "{\"cod\":401,\"message\":\"Invalid API key\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "BAD", execWithRetries(0));
            assertThrows(InvalidApiKeyException.class,
                    () -> cw.fetchByCoords(1.0, 2.0, "X", "standard", "en"));
        } finally {
            srv.stop();
        }
    }

    /** 429 → RateLimitedException (без ретраев, когда retries=0). */
    @Test
    void http429RateLimited() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 429, "{\"cod\":429,\"message\":\"Too Many Requests\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execWithRetries(0));
            assertThrows(RateLimitedException.class,
                    () -> cw.fetchByCoords(1.0, 2.0, "X", "standard", "en"));
        } finally {
            srv.stop();
        }
    }

    /** 429 + Retry-After:0 при наличии ретраев → повтор и успех. */
    @Test
    void http429WithRetryAfterTriggersRetryAndSucceeds() throws Exception {
        final int[] call = {0};
        var srv = LocalStub.server(exchange -> {
            if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                if (call[0]++ == 0) {
                    var headers = exchange.getResponseHeaders();
                    headers.add("Retry-After", "0");
                    LocalStub.respondJson(exchange, 429, "{\"cod\":429,\"message\":\"Too Many Requests\"}");
                } else {
                    LocalStub.respondJson(exchange, 200, """
                      {"weather":[{"main":"Clear","description":"ok"}],
                       "main":{"temp":281},"wind":{"speed":1.0},
                       "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"X"}""");
                }
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execWithRetries(1));
            WeatherResponse r = cw.fetchByCoords(0, 0, "X", "standard", "en");
            assertEquals("X", r.name());
            assertEquals("Clear", r.weather().main());
        } finally {
            srv.stop();
        }
    }

    /** Битый JSON → ParsingException. */
    @Test
    void malformedJsonParsingException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, "{bad json");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execWithRetries(0));
            assertThrows(ParsingException.class,
                    () -> cw.fetchByCoords(0, 0, "X", "standard", "en"));
        } finally {
            srv.stop();
        }
    }

    /** Сетевой сбой после исчерпания ретраев → NetworkException. */
    @Test
    void networkErrorAfterMaxRetriesNetworkException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                try { exchange.getResponseBody().close(); } catch (Exception ignored) {}
                exchange.close();
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execWithRetries(1));
            assertThrows(NetworkException.class,
                    () -> cw.fetchByCoords(55.75, 37.61, "Moscow", "metric", "ru"));
        } finally {
            srv.stop();
        }
    }

    /** 5xx → HttpErrorException с кодом. */
    @Test
    void http5xxHttpErrorException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 502, "{\"message\":\"Bad Gateway\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execWithRetries(0));
            HttpErrorException ex = assertThrows(HttpErrorException.class,
                    () -> cw.fetchByCoords(10, 20, "X", "standard", "en"));
            assertEquals(502, ex.statusCode());
        } finally {
            srv.stop();
        }
    }

    /** Успешный ответ корректно парсится. */
    @Test
    void happyPathParsesCorrectly() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFixed("""
                {"weather":[{"main":"Clouds","description":"ok"}],
                 "main":{"temp":280,"feels_like":279},"visibility":10000,
                 "wind":{"speed":1.0},"dt":1,"sys":{"sunrise":1,"sunset":2},
                 "timezone":0,"name":"X"}""");
        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execWithRetries(0));
            WeatherResponse r = cw.fetchByCoords(50.0, 40.0, "Fallback", "standard", "en");
            assertEquals("Clouds", r.weather().main());
            assertEquals("ok", r.weather().description());
            assertEquals("X", r.name());
        } finally {
            srv.stop();
        }
    }

    /** Пустые units/lang → подставляются стандартные дефолты. */
    @Test
    void blankUnitsAndLangFallBackToDefaults() throws Exception {
        final StringBuilder captured = new StringBuilder();
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                captured.append(ex.getRequestURI().getQuery());
                LocalStub.respondJson(ex, 200, """
                  {"weather":[{"main":"Clear","description":"ok"}],
                   "main":{"temp":281},"wind":{"speed":1.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"X"}""");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"nf\"}");
            }
        });
        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", exec());
            WeatherResponse r = cw.fetchByCoords(55.7, 37.6, "X", "", "");
            String q = captured.toString();
            assertTrue(q.contains("units=standard"), q);
            assertTrue(q.contains("lang=en"), q);
            assertEquals("X", r.name());
        } finally { srv.stop(); }
    }

    /** 404 от weather → CityNotFoundException. */
    @Test
    void weather404IsCityNotFound() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            } else {
                LocalStub.respondJson(ex, 200, "{\"ok\":true}");
            }
        });
        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execWithRetries(0));
            var ex = assertThrows(CityNotFoundException.class,
                    () -> cw.fetchByCoords(0, 0, "X", "metric", "ru"));
            assertTrue(ex.getMessage().toLowerCase().contains("not found"));
        } finally { srv.stop(); }
    }

    /** Блок wind присутствует, но speed отсутствует → null в модели. */
    @Test
    void windBlockPresentButSpeedMissingYieldsNull() throws Exception {
        var srv = LocalStub.serverGeoThenWeatherFixed("""
          {"weather":[{"main":"Clear","description":"ok"}],
           "main":{"temp":10},
           "wind":{},
           "dt":1,"sys":{"sunrise":1,"sunset":2},"timezone":0,"name":"X"}
        """);
        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", exec());
            WeatherResponse r = cw.fetchByCoords(0, 0, "X", "metric", "ru");
            assertNull(r.wind().speed());
        } finally { srv.stop(); }
    }
}
