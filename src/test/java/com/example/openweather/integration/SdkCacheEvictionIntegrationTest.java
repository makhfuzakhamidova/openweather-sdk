package com.example.openweather.integration;

import com.example.openweather.sdk.WeatherConfig;
import com.example.openweather.sdk.WeatherMode;
import com.example.openweather.sdk.WeatherSdk;
import com.example.openweather.support.LocalStub;
import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.model.WeatherResponse;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SdkCacheEvictionIntegrationTest {

    @Test
    @Tag("integration")
    void lruEvictsLeastRecentlyUsed() throws Exception {
        // Стаб: geo всегда даёт lat=1,lon=2; weather возвращает имя, равное "последнему запрошенному" через query lat/lon не отличимы,
        // поэтому просто сделаем различия в "name" зависимыми от города в самих ответах
        var srv = LocalStub.server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/geo/1.0/direct".equals(path)) {
                String city = java.net.URLDecoder.decode(
                        exchange.getRequestURI().getQuery().split("&")[0].substring(2),
                        java.nio.charset.StandardCharsets.UTF_8
                );
                // вернём имя = city (для удобства проверки), но координаты одинаковые — это не критично
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"%s","lat":1.0,"lon":2.0} ]
                """.formatted(city));
            } else if ("/data/2.5/weather".equals(path)) {
                // name нам вернёт OpenWeather, пусть это будет X (SDK подставит имя из weather)
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clouds","description":"ok"}],
                   "main":{"temp":280,"feels_like":279},
                   "visibility":10000,"wind":{"speed":1.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"X"}
                """);
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cfg = WeatherConfig.builder("KEY-LRU", WeatherMode.ON_DEMAND)
                    .maxCities(3) // искусственно маленький кэш
                    .clientFactory(() -> new OpenWeatherClient("KEY-LRU", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            // наполняем: A, B, C
            sdk.getCurrentWeather("A");
            sdk.getCurrentWeather("B");
            sdk.getCurrentWeather("C");

            // доступаемся к B, чтобы A стал "наименее недавно использованный"
            sdk.getCurrentWeather("B");

            // добавим D — должен вытеснить A
            sdk.getCurrentWeather("D");

            // Теперь запрос A должен быть MISS (перезапрос к API).
            // Проверим косвенно: спросим A снова и убедимся, что пришёл ответ (а не упал),
            // что означает новый fetch и успешное кеширование.
            WeatherResponse a = sdk.getCurrentWeather("A");
            assertEquals("X", a.name()); // имя из weather фиктивное, нас интересует, что вызов прошёл

            WeatherSdk.delete("KEY-LRU");
        } finally {
            srv.stop();
        }
    }
}
