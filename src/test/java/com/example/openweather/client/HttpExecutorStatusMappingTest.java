package com.example.openweather.client;

import com.example.openweather.error.HttpErrorException;
import com.example.openweather.error.InvalidApiKeyException;
import com.example.openweather.error.RateLimitedException;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Тесты маппинга HTTP-статусов в исключения на уровне HttpExecutor. */
class HttpExecutorStatusMappingTest {

    private static HttpExecutor exec() {
        // без ретраев — проверяем чистый маппинг статусов
        return new HttpExecutor(
                Duration.ofMillis(150),
                0,
                Duration.ofMillis(10),
                Duration.ofMillis(10),
                2.0,
                false,
                "UA"
        );
    }

    /** 401 → InvalidApiKeyException. */
    @Test
    void maps401ToInvalidApiKey() throws Exception {
        var srv = LocalStub.server(ex -> LocalStub.respondJson(ex, 401, "{\"cod\":401,\"message\":\"bad key\"}"));
        try {
            assertThrows(InvalidApiKeyException.class, () -> exec().getJson(srv.baseUrl() + "/any"));
        } finally { srv.stop(); }
    }

    /** 429 → RateLimitedException; Retry-After=0 не влияет. */
    @Test
    void maps429ToRateLimited() throws Exception {
        var srv = LocalStub.server(ex -> {
            ex.getResponseHeaders().add("Retry-After", "0");
            LocalStub.respondJson(ex, 429, "{\"cod\":429,\"message\":\"too many\"}");
        });
        try {
            assertThrows(RateLimitedException.class, () -> exec().getJson(srv.baseUrl() + "/any"));
        } finally { srv.stop(); }
    }

    /** 5xx → HttpErrorException, тело ответа сохраняется. */
    @Test
    void maps5xxToHttpErrorAndKeepsBody() throws Exception {
        var srv = LocalStub.server(ex -> LocalStub.respondJson(ex, 503, "{\"error\":\"down\"}"));
        try {
            var ex = assertThrows(HttpErrorException.class, () -> exec().getJson(srv.baseUrl() + "/z"));
            assertEquals(503, ex.statusCode());
            assertNotNull(ex.responseBody());
            assertTrue(ex.responseBody().contains("down"));
        } finally { srv.stop(); }
    }

    /**
     * Проверяем: неожиданный 4xx (например, 404) не ретраится и маппится в общий HttpErrorException.
     */
    @Test
    void mapsUnexpected4xxToHttpErrorNoRetry() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        var srv = LocalStub.server(ex -> {
            calls.incrementAndGet();
            LocalStub.respondJson(ex, 404, "{\"cod\":404,\"message\":\"not found\"}");
        });
        try {
            var http = exec();
            var ex = assertThrows(HttpErrorException.class, () -> http.getJson(srv.baseUrl() + "/any"));
            assertEquals(404, ex.statusCode());
            assertTrue(ex.getMessage().toLowerCase().contains("not found"));
            // важно: без ретраев на 4xx
            assertEquals(1, calls.get(), "4xx must not be retried at HttpExecutor level");
        } finally {
            srv.stop();
        }
    }
}
