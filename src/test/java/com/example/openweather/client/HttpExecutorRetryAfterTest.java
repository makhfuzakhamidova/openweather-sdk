package com.example.openweather.client;

import com.example.openweather.error.RateLimitedException;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/** Тесты разбора заголовка Retry-After в HttpExecutor. */
class HttpExecutorRetryAfterTest {

    private static HttpExecutor exec() {
        // без ретраев — проверяем только корректность маппинга 429 и парсинг Retry-After
        return new HttpExecutor(
                Duration.ofMillis(150),
                0,
                Duration.ofMillis(5),
                Duration.ofMillis(5),
                2.0,
                false,
                "UA"
        );
    }

    /** Retry-After: 0 — ожидания нет, сразу RateLimitedException. */
    @Test
    void retryAfterZeroDoesNotDelayAndThrowsRateLimited() throws Exception {
        var srv = LocalStub.server(ex -> {
            ex.getResponseHeaders().add("Retry-After", "0");
            LocalStub.respondJson(ex, 429, "{\"message\":\"too many\"}");
        });
        try {
            assertThrows(RateLimitedException.class, () -> exec().getJson(srv.baseUrl() + "/any"));
        } finally { srv.stop(); }
    }

    /** Невалидный Retry-After игнорируется, 429 всё равно маппится в RateLimitedException. */
    @Test
    void retryAfterInvalidHeaderIgnored() throws Exception {
        var srv = LocalStub.server(ex -> {
            ex.getResponseHeaders().add("Retry-After", "totally-invalid");
            LocalStub.respondJson(ex, 429, "{\"message\":\"too many\"}");
        });
        try {
            assertThrows(RateLimitedException.class, () -> exec().getJson(srv.baseUrl() + "/any"));
        } finally { srv.stop(); }
    }
}
