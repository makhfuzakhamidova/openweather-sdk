package com.example.openweather.error;

import com.example.openweather.client.GeoClient;
import com.example.openweather.client.HttpExecutor;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Маппинг ошибок в GeoClient: 401/429/5xx, 404 (city not found), сетевые обрывы и битый JSON.
 */
class GeoClientErrorTests {

    /**
     * Базовый HttpExecutor без ретраев, чтобы проверять чистый маппинг статусов.
     */
    private static HttpExecutor exec() {
        return new HttpExecutor(Duration.ofMillis(200), 0, Duration.ofMillis(5), Duration.ofMillis(20), 2.0, false, "Test-UA");
    }

    /**
     * 401 → InvalidApiKeyException (сообщение присутствует).
     */
    @Test
    void invalidApiKey_WithMessage() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 401, "{\"cod\":401,\"message\":\"Invalid API key\"}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var geo = new GeoClient(srv.baseUrl(), "K", exec());
            assertThrows(InvalidApiKeyException.class, () -> geo.geocodeFirst("Paris", "en"));
        } finally {
            srv.stop();
        }
    }

    /**
     * 401 без message → всё равно InvalidApiKeyException.
     */
    @Test
    void invalidApiKey_WithoutMessage() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 401, "{\"cod\":401}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var geo = new GeoClient(srv.baseUrl(), "K", exec());
            assertThrows(InvalidApiKeyException.class, () -> geo.geocodeFirst("City", "en"));
        } finally {
            srv.stop();
        }
    }

    /**
     * 429 → RateLimitedException.
     */
    @Test
    void rateLimited_429() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 429, "{\"cod\":429,\"message\":\"Too many requests\"}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var geo = new GeoClient(srv.baseUrl(), "K", exec());
            assertThrows(RateLimitedException.class, () -> geo.geocodeFirst("Paris", "en"));
        } finally {
            srv.stop();
        }
    }

    /**
     * 5xx → HttpErrorException с корректным статус-кодом.
     */
    @Test
    void serverError_5xx() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 503, "{\"message\":\"maintenance\"}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var geo = new GeoClient(srv.baseUrl(), "K", exec());
            var ex = assertThrows(HttpErrorException.class, () -> geo.geocodeFirst("Paris", "en"));
            assertEquals(503, ex.statusCode());
        } finally {
            srv.stop();
        }
    }

    /**
     * 200 + пустой массив → CityNotFoundException.
     */
    @Test
    void emptyArray_CityNotFound() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 200, "[]");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var geo = new GeoClient(srv.baseUrl(), "K", exec());
            assertThrows(CityNotFoundException.class, () -> geo.geocodeFirst("Nowhere", "en"));
        } finally {
            srv.stop();
        }
    }

    /**
     * 404 от geo → CityNotFoundException (по нашей политике маппинга).
     */
    @Test
    void geo404_CityNotFound() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            } else {
                LocalStub.respondJson(ex, 200, "[]");
            }
        });
        try {
            var geo = new GeoClient(srv.baseUrl(), "K", exec());
            assertThrows(CityNotFoundException.class, () -> geo.geocodeFirst("City", "en"));
        } finally {
            srv.stop();
        }
    }

    /**
     * Битый JSON → ParsingException.
     */
    @Test
    void malformedJson_ParsingException() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 200, "{bad json");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var geo = new GeoClient(srv.baseUrl(), "K", exec());
            assertThrows(ParsingException.class, () -> geo.geocodeFirst("Rome", "en"));
        } finally {
            srv.stop();
        }
    }

    /**
     * Обрыв соединения после 1 ретрая → NetworkException.
     */
    @Test
    void connectionTornAfterRetries_NetworkException() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                try {
                    ex.getResponseBody().close();
                } catch (Exception ignored) {
                }
                ex.close(); // имитация IOException
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var http = new HttpExecutor(Duration.ofMillis(200), 1, // один ретрай
                    Duration.ofMillis(10), Duration.ofMillis(20), 2.0, true, "UA");
            var geo = new GeoClient(srv.baseUrl(), "K", http);
            assertThrows(NetworkException.class, () -> geo.geocodeFirst("Paris", "en"));
        } finally {
            srv.stop();
        }
    }
}
