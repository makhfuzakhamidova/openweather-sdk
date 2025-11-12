package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет, что units/lang реально попадают в HTTP-запросы.
 * ВАЖНО: при использовании clientFactory ответственность за units/lang лежит на фабрике.
 */
class SdkUnitsLangPropagationTest {

    @Test
    void unitsAndLangAreSentFromConfiguredClientFactory() throws Exception {
        final StringBuilder capturedGeo = new StringBuilder();
        final StringBuilder capturedWeather = new StringBuilder();

        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            String q = exchange.getRequestURI().getQuery();
            if ("/geo/1.0/direct".equals(path)) {
                capturedGeo.append(q); // q=City&limit=1&appid=KEY
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":55.75,"lon":37.61} ]
                """);
            } else if ("/data/2.5/weather".equals(path)) {
                capturedWeather.append(q); // lat=..&lon=..&units=metric&lang=ru&appid=KEY
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clear","description":"ясно"}],
                   "main":{"temp":10,"feels_like":8},"visibility":10000,
                   "wind":{"speed":2.0},"dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"Moscow"}
                """);
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            // Конфиг + фабрика клиента. Фабрика ДОЛЖНА выставлять units/lang.
            var cfg = WeatherConfig.builder("KEY", WeatherMode.ON_DEMAND)
                    .units(WeatherUnits.METRIC)
                    .lang("ru")
                    .clientFactory(() -> new OpenWeatherClient(
                            "KEY",
                            srv.baseUrl(),
                            Duration.ofSeconds(1),
                            0,                          // retries
                            Duration.ofMillis(1),
                            Duration.ofMillis(1),
                            1.0,
                            false,
                            "UA",
                            "metric",                   // <- важно: units
                            "ru"                        // <- важно: lang
                    ))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);
            WeatherResponse r = sdk.getCurrentWeather("Moscow");

            // --- geo: q=moscow присутствует
            String geoQ = capturedGeo.toString();
            assertTrue(geoQ.contains("q="), "Geo query must contain q param: " + geoQ);

            String qValue = null;
            for (String pair : geoQ.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && pair.substring(0, eq).equals("q")) {
                    qValue = pair.substring(eq + 1);
                    break;
                }
            }
            assertNotNull(qValue, "Param 'q' not found in: " + geoQ);

            String decodedQ = URLDecoder.decode(qValue, StandardCharsets.UTF_8);
            assertEquals("moscow", decodedQ.toLowerCase(Locale.ROOT), "Geo q value mismatch (case-insensitive)");

            // --- weather: проверяем units/lang
            String weatherQ = capturedWeather.toString();
            assertTrue(weatherQ.contains("units=metric"), weatherQ);
            assertTrue(weatherQ.contains("lang=ru"), weatherQ);

            assertEquals("Moscow", r.name());

            WeatherSdk.delete("KEY");
        } finally {
            srv.stop();
        }
    }
}
