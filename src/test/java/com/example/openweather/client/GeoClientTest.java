package com.example.openweather.client;

import com.example.openweather.error.*;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Тесты геокодера: выбор первой записи и проброс ошибок/аномалий.
 */
class GeoClientTest {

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

    /** 401 должен маппиться в InvalidApiKeyException. */
    @Test
    void http401InvalidApiKey() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 401, "{\"cod\":401,\"message\":\"Invalid API key\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "BAD", execWithRetries(0));
            var ex = assertThrows(InvalidApiKeyException.class, () -> geo.geocodeFirst("Paris", "en"));
            assertTrue(ex.getMessage().toLowerCase().contains("invalid api key"));
        } finally { srv.stop(); }
    }

    /** 429 должен маппиться в RateLimitedException. */
    @Test
    void http429RateLimited() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 429, "{\"cod\":429,\"message\":\"Too Many Requests\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(0));
            assertThrows(RateLimitedException.class, () -> geo.geocodeFirst("Paris", "en"));
        } finally { srv.stop(); }
    }

    /** Пустой список из геокодера должен приводить к CityNotFoundException. */
    @Test
    void emptyResultsCityNotFound() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, "[]");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(0));
            assertThrows(CityNotFoundException.class, () -> geo.geocodeFirst("Nowhere", "en"));
        } finally { srv.stop(); }
    }

    /** Битый JSON должен приводить к ParsingException. */
    @Test
    void malformedJsonParsingException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, "{bad json");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(0));
            assertThrows(ParsingException.class, () -> geo.geocodeFirst("Rome", "en"));
        } finally { srv.stop(); }
    }

    /** Сетевой обрыв после ретраев должен завершаться NetworkException. */
    @Test
    void networkErrorAfterMaxRetriesNetworkException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                try { exchange.getResponseBody().close(); } catch (Exception ignored) {}
                exchange.close();
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(1));
            assertThrows(NetworkException.class, () -> geo.geocodeFirst("Berlin", "en"));
        } finally { srv.stop(); }
    }

    /** Любой 5xx должен маппиться в HttpErrorException с корректным статусом. */
    @Test
    void http5xxHttpErrorException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 503, "{\"message\":\"Service Unavailable\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(0));
            HttpErrorException ex = assertThrows(HttpErrorException.class, () -> geo.geocodeFirst("Madrid", "en"));
            assertEquals(503, ex.statusCode());
        } finally { srv.stop(); }
    }

    /** Пустой lang → подставляется en в запросе. */
    @Test
    void blankLangFallsBackToEn() throws Exception {
        final StringBuilder captured = new StringBuilder();
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                captured.append(ex.getRequestURI().getQuery()); // q=..&limit=1&lang=en&appid=K
                LocalStub.respondJson(ex, 200, "[{\"name\":\"City\",\"lat\":1.0,\"lon\":2.0}]");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(0));
            var g = geo.geocodeFirst("City", ""); // пустой lang
            assertTrue(captured.toString().contains("lang=en"), "должен быть lang=en по умолчанию");
            assertEquals("City", g.name());
        } finally {
            srv.stop();
        }
    }

    /** 429 + Retry-After:0 при включённых ретраях приводит к повтору и успеху. */
    @Test
    void http429WithRetryAfterTriggersRetryAndSucceeds() throws Exception {
        final int[] call = {0};
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                if (call[0]++ == 0) {
                    ex.getResponseHeaders().add("Retry-After", "0");
                    LocalStub.respondJson(ex, 429, "{\"cod\":429,\"message\":\"Too Many Requests\"}");
                } else {
                    LocalStub.respondJson(ex, 200, """
                  [ {"name":"Paris","lat":48.85,"lon":2.35} ]
                """);
                }
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(1));
            var g = geo.geocodeFirst("Paris", "en");
            assertEquals("Paris", g.name());
            assertEquals(48.85, g.lat(), 1e-6);
        } finally { srv.stop(); }
    }

    /** Параметр q должен URL-кодироваться, а limit=1 всегда присутствовать. */
    @Test
    void encodesCityAndAddsLimitOne() throws Exception {
        final StringBuilder captured = new StringBuilder();

        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                captured.append(ex.getRequestURI().getQuery());
                LocalStub.respondJson(ex, 200, """
              [ {"name":"New York","lat":40.71,"lon":-74.00} ]
            """);
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(0));
            var g = geo.geocodeFirst("New York", "en");

            String q = captured.toString();
            assertTrue(q.contains("q=New+York"), "q must be URL-encoded (spaces as +): " + q);
            assertTrue(q.contains("limit=1"), "limit=1 must be present: " + q);
            assertEquals("New York", g.name());
        } finally { srv.stop(); }
    }

    /** 200 OK, но первый элемент без lat/lon — это ошибка парсинга. */
    @Test
    void okResponseButMissingLatLonYieldsParsingException() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                // Первый элемент «ломаный»
                LocalStub.respondJson(ex, 200, """
              [ {"name":"X"}, {"name":"Paris","lat":48.85,"lon":2.35} ]
            """);
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var geo = new GeoClient(srv.baseUrl(), "K", execWithRetries(0));
            assertThrows(ParsingException.class, () -> geo.geocodeFirst("Paris", "en"));
        } finally { srv.stop(); }
    }
}
