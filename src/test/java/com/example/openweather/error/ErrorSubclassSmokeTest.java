package com.example.openweather.error;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Дымовые проверки подклассов WeatherSdkException.
 * Цель — минимально подтвердить корректные сообщения и причины.
 */
class ErrorSubclassSmokeTest {

    /**
     * InvalidApiKeyException: хранит переданное сообщение.
     */
    @Test
    void invalidApiKeyMessage() {
        var e = new InvalidApiKeyException("bad key");
        assertEquals("bad key", e.getMessage());
    }

    /**
     * RateLimitedException: toString() содержит имя класса (для быстрой диагностики).
     */
    @Test
    void rateLimitedToStringContainsClassName() {
        var e = new RateLimitedException("slow down");
        assertTrue(e.toString().contains("RateLimited"));
    }

    /**
     * NetworkException: хранит cause.
     */
    @Test
    void networkExceptionCarriesCause() {
        var cause = new RuntimeException("io");
        var e = new NetworkException("timeout", cause);
        assertSame(cause, e.getCause());
        assertTrue(e.getCause().getMessage().contains("io"));
    }

    /**
     * ParsingException: хранит сообщение и cause.
     */
    @Test
    void parsingExceptionCarriesMessageAndCause() {
        var cause = new RuntimeException("bad json");
        var e = new ParsingException("parse error", cause);
        assertTrue(e.getMessage().contains("parse"));
        assertSame(cause, e.getCause());
    }

    /**
     * CityNotFoundException: хранит название/сообщение.
     */
    @Test
    void cityNotFoundMessage() {
        var e = new CityNotFoundException("Nowhere");
        assertTrue(e.getMessage().contains("Nowhere"));
    }
}
