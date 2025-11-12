package com.example.openweather.error;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Поведение HttpErrorException: статус, message и toString().
 */
class HttpErrorExceptionBehaviorTest {

    /** getMessage(): содержит статус и текст, но не тело ответа. */
    @Test
    void messageContainsStatusAndText_withoutBody() {
        var ex = new HttpErrorException(404, "Not found", "{\"x\":1}");
        var msg = ex.getMessage();

        assertTrue(msg.contains("404"));
        assertTrue(msg.contains("Not found"));
        assertFalse(msg.contains("x")); // тело не должно попадать в message
    }

    /** toString(): включает статус, текст и тело, если оно есть. */
    @Test
    void toStringIncludesBodyWhenPresent() {
        var ex = new HttpErrorException(503, "Service unavailable", "{\"error\":\"down\"}");
        var s = ex.toString();

        assertTrue(s.contains("503"));
        assertTrue(s.contains("Service unavailable"));
        assertTrue(s.contains("down")); // тело видно в toString()
    }

    /** toString(): устойчив к null body. */
    @Test
    void toStringHandlesNullBody() {
        var ex = new HttpErrorException(500, "Internal", null);
        var s = ex.toString();

        assertTrue(s.contains("500"));
        assertTrue(s.contains("Internal"));
    }

    /** Конструктор и геттеры: статус доступен, message непустой. */
    @Test
    void constructorCarriesStatusAndNonBlankMessage() {
        var ex = new HttpErrorException(503, "Service unavailable", "{\"error\":\"down\"}");

        assertEquals(503, ex.statusCode());
        assertNotNull(ex.getMessage());
        assertFalse(ex.getMessage().isBlank());
    }
}
