package com.example.openweather.util;

import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Мини-проверки ObjectMapper из Json.
 */
class JsonMapperTest {

    /** Синглтон: повторные вызовы возвращают один и тот же ObjectMapper. */
    @Test
    void mapperIsSingleton() {
        var a = Json.mapper();
        var b = Json.mapper();
        assertSame(a, b, "Json.mapper() должен возвращать один экземпляр");
    }

    /** Конфигурация по умолчанию: отключен FAIL_ON_EMPTY_BEANS. */
    @Test
    void mapperHasExpectedDefaults() {
        var m = Json.mapper();
        assertFalse(
                m.isEnabled(SerializationFeature.FAIL_ON_EMPTY_BEANS),
                "Ожидали, что FAIL_ON_EMPTY_BEANS выключен"
        );
    }
}