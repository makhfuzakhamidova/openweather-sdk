package examples;

import com.example.openweather.sdk.*;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.util.Json;
import com.example.openweather.util.ConfigLoader;

/**
 * Пример использования SDK:
 *  - загружает API key и настройки из application.properties
 *  - создаёт WeatherSdk
 *  - получает погоду для города
 *  - печатает JSON
 *  - закрывает SDK (delete)
 */
public class Demo {
    public static void main(String[] args) throws Exception {

        var cfg = ConfigLoader.buildConfig();
        var sdk = WeatherSdk.getInstance(cfg);

        WeatherResponse moscow = sdk.getCurrentWeather("Moscow");

        System.out.println(
                Json.mapper()
                        .writerWithDefaultPrettyPrinter()
                        .writeValueAsString(moscow)
        );

        WeatherSdk.delete(cfg.apiKey());
    }
}
