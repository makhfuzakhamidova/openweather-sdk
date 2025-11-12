package com.example.openweather.error;

import com.example.openweather.client.CurrentWeatherClient;
import com.example.openweather.client.HttpExecutor;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверки маппинга ошибок в CurrentWeatherClient (без ретраев).
 */
class CurrentWeatherClientErrorTest {

    /** HttpExecutor без ретраев: валидируем чистое сопоставление статусов в исключения. */
    private static HttpExecutor execNoRetry() {
        return new HttpExecutor(
                Duration.ofMillis(200),
                0,                          // no retries
                Duration.ofMillis(5),
                Duration.ofMillis(20),
                2.0,
                false,
                "Test-UA"
        );
    }

    /** 401 → InvalidApiKeyException. */
    @Test
    void invalidApiKeyMapsToInvalidApiKeyException() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 401, "{\"cod\":401,\"message\":\"Invalid API key\"}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execNoRetry());
            assertThrows(InvalidApiKeyException.class,
                    () -> cw.fetchByCoords(1, 2, "X", "standard", "en"));
        } finally {
            srv.stop();
        }
    }

    /** 429 → RateLimitedException (без ожиданий, т.к. ретраев нет). */
    @Test
    void rateLimitedMapsToRateLimitedException() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 429, "{\"cod\":429,\"message\":\"Too many requests\"}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execNoRetry());
            assertThrows(RateLimitedException.class,
                    () -> cw.fetchByCoords(1, 2, "X", "standard", "en"));
        } finally {
            srv.stop();
        }
    }

    /** 5xx → HttpErrorException с сохранённым статусом. */
    @Test
    void serverErrorMapsToHttpErrorException() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 502, "{\"message\":\"bad gateway\"}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execNoRetry());
            var ex = assertThrows(HttpErrorException.class,
                    () -> cw.fetchByCoords(1, 2, "X", "standard", "en"));
            assertEquals(502, ex.statusCode());
        } finally {
            srv.stop();
        }
    }

    /** Некорректный JSON (200, но битое тело) → ParsingException. */
    @Test
    void malformedJsonMapsToParsingException() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 200, "{bad json");
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", execNoRetry());
            assertThrows(ParsingException.class,
                    () -> cw.fetchByCoords(1, 2, "X", "standard", "en"));
        } finally {
            srv.stop();
        }
    }

    /** Обрыв соединения с 1 ретраем → NetworkException после исчерпания попыток. */
    @Test
    void connectionTornAfterRetriesMapsToNetworkException() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                try { ex.getResponseBody().close(); } catch (Exception ignored) {}
                ex.close(); // имитируем IOException/connection reset
            } else {
                LocalStub.respondJson(ex, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var ex = new HttpExecutor(
                    Duration.ofMillis(200),
                    1,                          // один ретрай
                    Duration.ofMillis(10),
                    Duration.ofMillis(20),
                    2.0,
                    true,
                    "UA"
            );
            var cw = new CurrentWeatherClient(srv.baseUrl(), "K", ex);
            assertThrows(NetworkException.class,
                    () -> cw.fetchByCoords(1, 2, "X", "standard", "en"));
        } finally {
            srv.stop();
        }
    }
}
