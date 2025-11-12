package com.example.openweather.error;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Прокидывание исключений фасадом OpenWeatherClient без изменения семантики.
 */
class OpenWeatherClientErrorPropagationTest {

    /** Фасад должен прокинуть InvalidApiKeyException, пришедший с geo. */
    @Test
    void facadePropagatesInvalidApiKeyFromGeo() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 401, "{\"cod\":401,\"message\":\"Invalid API key\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var cli = new OpenWeatherClient("K", srv.baseUrl(),
                    Duration.ofSeconds(1), 0,
                    Duration.ofMillis(1), Duration.ofMillis(1),
                    1.0, false, "UA", "standard", "en");
            assertThrows(InvalidApiKeyException.class, () -> cli.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** Фасад должен прокинуть RateLimitedException, пришедший с weather. */
    @Test
    void facadePropagatesRateLimitFromWeather() throws Exception {
        var srv = LocalStub.server(exchange -> {
            var path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                LocalStub.respondJson(exchange, 429, "{\"cod\":429,\"message\":\"Too many requests\"}");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var cli = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(RateLimitedException.class, () -> cli.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** Фасад должен прокинуть ParsingException, если weather вернул битый JSON. */
    @Test
    void facadePropagatesParsingFromWeather() throws Exception {
        var srv = LocalStub.server(exchange -> {
            var path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                LocalStub.respondJson(exchange, 200, "{bad json");
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });
        try {
            var cli = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(ParsingException.class, () -> cli.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** Фасад должен прокинуть HttpErrorException, если geo отвечает 5xx. */
    @Test
    void propagates5xxFromGeo() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 503, "{\"m\":\"down\"}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"m\":\"nf\"}");
            }
        });
        try {
            var cli = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(HttpErrorException.class, () -> cli.fetchByCity("City"));
        } finally { srv.stop(); }
    }

    /** Фасад должен прокинуть HttpErrorException, если weather отвечает 5xx. */
    @Test
    void propagates5xxFromWeather() throws Exception {
        var srv = LocalStub.server(ex -> {
            if ("/geo/1.0/direct".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]
                """);
            } else if ("/data/2.5/weather".equals(ex.getRequestURI().getPath())) {
                LocalStub.respondJson(ex, 503, "{\"m\":\"down\"}");
            } else {
                LocalStub.respondJson(ex, 404, "{\"m\":\"nf\"}");
            }
        });
        try {
            var cli = new OpenWeatherClient("K", srv.baseUrl());
            assertThrows(HttpErrorException.class, () -> cli.fetchByCity("City"));
        } finally { srv.stop(); }
    }
}
