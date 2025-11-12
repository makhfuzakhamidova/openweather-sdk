package com.example.openweather.error;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Маппинг статусов из geo/weather в типизированные исключения на уровне фасада OpenWeatherClient.
 */
class OpenWeatherClientErrorMappingTest {

    /** 401 от geo → InvalidApiKeyException. */
    @Test
    void facade401FromGeo_mapsToInvalidApiKey() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 401, "{\"cod\":401,\"message\":\"Invalid API key\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var client = new OpenWeatherClient("K", srv.baseUrl(),
                    Duration.ofMillis(200), 0,
                    Duration.ofMillis(1), Duration.ofMillis(1),
                    1.0, false, "UA",
                    "standard", "en");
            assertThrows(InvalidApiKeyException.class, () -> client.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** 429 от weather → RateLimitedException. */
    @Test
    void facade429FromWeather_mapsToRateLimited() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]
                """);
            } else if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 429, "{\"cod\":429,\"message\":\"Too Many Requests\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var client = new OpenWeatherClient("K", srv.baseUrl(),
                    Duration.ofMillis(200), 0,
                    Duration.ofMillis(1), Duration.ofMillis(1),
                    1.0, false, "UA",
                    "standard", "en");
            assertThrows(RateLimitedException.class, () -> client.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** 5xx от weather → HttpErrorException со статусом из ответа. */
    @Test
    void facade5xxFromWeather_mapsToHttpErrorException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]
                """);
            } else if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 500, "{\"message\":\"internal\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var client = new OpenWeatherClient("K", srv.baseUrl(),
                    Duration.ofMillis(200), 0,
                    Duration.ofMillis(1), Duration.ofMillis(1),
                    1.0, false, "UA",
                    "standard", "en");
            var ex = assertThrows(HttpErrorException.class, () -> client.fetchByCity("City"));
            assertEquals(500, ex.statusCode());
        } finally { srv.stop(); }
    }

    /** Поломанный JSON от geo → ParsingException. */
    @Test
    void facadeMalformedGeo_mapsToParsingException() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, "{bad json");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var client = new OpenWeatherClient("K", srv.baseUrl(),
                    Duration.ofMillis(200), 0,
                    Duration.ofMillis(1), Duration.ofMillis(1),
                    1.0, false, "UA",
                    "standard", "en");
            assertThrows(ParsingException.class, () -> client.fetchByCity("City"));
        } finally { srv.stop(); }
    }
}
