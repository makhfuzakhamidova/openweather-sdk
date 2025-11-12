package com.example.openweather.client;

import com.example.openweather.error.NetworkException;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Тесты ретраев/бэкоффа/прерываний/таймаутов в HttpExecutor. */
class HttpExecutorRetryPolicyTest {

    private static HttpExecutor exec(boolean jitter, Duration initial, Duration max, int retries, Duration timeout) {
        return new HttpExecutor(timeout, retries, initial, max, 2.0, jitter, "UA");
    }

    /** IO-ошибки ретраятся до лимита, затем — NetworkException. */
    @Test
    void retriesIoFailuresUntilMaxThenNetworkException() throws Exception {
        var attempts = new AtomicInteger();
        var srv = LocalStub.server(exchange -> {
            attempts.incrementAndGet();
            try { exchange.getResponseBody().close(); } catch (Exception ignored) {}
            exchange.close(); // имитация IOException
        });
        try {
            var http = exec(true, Duration.ofMillis(5), Duration.ofMillis(8), 2, Duration.ofMillis(100));
            assertThrows(NetworkException.class, () -> http.getJson(srv.baseUrl() + "/data"));
            assertTrue(attempts.get() >= 3); // 1 попытка + 2 ретрая
        } finally { srv.stop(); }
    }

    /** Бэкофф с джиттером ограничивается max; успех на второй попытке. */
    @Test
    void backoffWithJitterCappedByMax_successOnSecondAttempt() throws Exception {
        var first = new AtomicInteger(0);
        var srv = LocalStub.server(exchange -> {
            if (first.getAndIncrement() == 0) {
                try { exchange.getResponseBody().close(); } catch (Exception ignored) {}
                exchange.close();
            } else {
                LocalStub.respondJson(exchange, 200, "{\"ok\":true}");
            }
        });
        try {
            var http = exec(true, Duration.ofMillis(5), Duration.ofMillis(5), 1, Duration.ofMillis(100));
            String body = http.getJson(srv.baseUrl() + "/data");
            assertTrue(body.contains("ok"));
        } finally { srv.stop(); }
    }

    /** Превышение per-request timeout приводит к NetworkException. */
    @Test
    void timeoutProducesNetworkException() throws Exception {
        var srv = LocalStub.server(ex -> {
            try { Thread.sleep(300); } catch (InterruptedException ignored) {}
            LocalStub.respondJson(ex, 200, "{\"ok\":true}");
        });
        try {
            var http = exec(false, Duration.ofMillis(10), Duration.ofMillis(10), 0, Duration.ofMillis(100));
            assertThrows(NetworkException.class, () -> http.getJson(srv.baseUrl() + "/slow"));
        } finally { srv.stop(); }
    }

    /** Прерывание во время ожидания бэкоффа сохраняет флаг и маппится в NetworkException. */
    @Test
    void interruptedDuringBackoff_preservesInterruptAndMapsToNetworkException() throws Exception {
        var srv = LocalStub.server(ex -> LocalStub.respondJson(ex, 500, "{\"msg\":\"err\"}"));
        try {
            var http = exec(false, Duration.ofMillis(50), Duration.ofMillis(50), 1, Duration.ofMillis(100));
            Thread.currentThread().interrupt(); // спровоцируем InterruptedException в sleep
            try {
                assertThrows(NetworkException.class, () -> http.getJson(srv.baseUrl() + "/x"));
            } finally {
                assertTrue(Thread.currentThread().isInterrupted());
                Thread.interrupted(); // сброс
            }
        } finally { srv.stop(); }
    }
}
