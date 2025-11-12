package com.example.openweather.client;

import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.error.ParsingException;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.util.Json;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * CurrentWeatherClient — запрос текущей погоды по координатам
 *   /data/2.5/weather?lat=...&lon=...&units=...&lang=...&appid=...
 * Возвращает нормализованный WeatherResponse.
 */
public final class CurrentWeatherClient {
    private final String baseUrl;
    private final String apiKey;
    private final HttpExecutor http;

    public CurrentWeatherClient(String baseUrl, String apiKey, HttpExecutor http) {
        if (apiKey == null || apiKey.isBlank()) throw new IllegalArgumentException("apiKey must not be blank");
        if (baseUrl == null || baseUrl.isBlank()) throw new IllegalArgumentException("baseUrl must not be blank");
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.http = http;
    }

    /**
     * Удобная перегрузка по умолчанию: standard/en
     */
    public WeatherResponse fetchByCoords(double lat, double lon, String fallbackName) throws WeatherSdkException {
        return fetchByCoords(lat, lon, fallbackName, "standard", "en");
    }

    /**
     * Запрос текущей погоды по координатам с явными единицами и локалью.
     * @param lat широта
     * @param lon долгота
     * @param fallbackName имя, если OpenWeather не вернуло name
     * @param unitsParam standard/metric/imperial (по умолчанию standard)
     * @param langParam  локаль текстов (по умолчанию en)
     */
    public WeatherResponse fetchByCoords(double lat,
                                         double lon,
                                         String fallbackName,
                                         String unitsParam,
                                         String langParam) throws WeatherSdkException {
        String u = (unitsParam == null || unitsParam.isBlank()) ? "standard"
                : URLEncoder.encode(unitsParam, StandardCharsets.UTF_8);
        String l = (langParam == null || langParam.isBlank()) ? "en"
                : URLEncoder.encode(langParam, StandardCharsets.UTF_8);

        String url = baseUrl + "/data/2.5/weather"
                + "?lat=" + lat
                + "&lon=" + lon
                + "&units=" + u
                + "&lang=" + l
                + "&appid=" + apiKey;

        String body = http.getJson(url); // здесь уже типизированные HTTP-ошибки
        try {
            var r = Json.mapper().readTree(body);

            var weatherArr = r.path("weather");
            String main = null, description = null;
            if (weatherArr.isArray() && !weatherArr.isEmpty()) {
                var w0 = weatherArr.get(0);
                main = textOrNull(w0, "main");
                description = textOrNull(w0, "description");
            }
            Double temp        = numOrNull(r.path("main"), "temp");
            Double feels       = numOrNull(r.path("main"), "feels_like");
            Integer visibility = intOrNull(r, "visibility");
            Double windSpeed   = numOrNull(r.path("wind"), "speed");
            Long dt            = longOrNull(r, "dt");
            Long sunrise       = longOrNull(r.path("sys"), "sunrise");
            Long sunset        = longOrNull(r.path("sys"), "sunset");
            Integer tz         = intOrNull(r, "timezone");

            String name = textOrNull(r, "name");
            if (name == null || name.isBlank()) {
                name = (fallbackName != null && !fallbackName.isBlank())
                        ? fallbackName
                        : ("(" + lat + "," + lon + ")");
            }

            return new WeatherResponse(
                    new WeatherResponse.Weather(main, description),
                    new WeatherResponse.Temperature(temp, feels),
                    visibility,
                    new WeatherResponse.Wind(windSpeed),
                    dt,
                    new WeatherResponse.Sys(sunrise, sunset),
                    tz,
                    name
            );
        } catch (Exception e) {
            throw new ParsingException("Failed to parse OpenWeather weather response", e);
        }
    }

    private static String textOrNull(com.fasterxml.jackson.databind.JsonNode n, String f) {
        var v = n.get(f);
        return v != null && !v.isNull() ? v.asText() : null;
    }

    private static Integer intOrNull(com.fasterxml.jackson.databind.JsonNode n, String f) {
        var v = n.get(f);
        return v != null && v.isNumber() ? v.intValue() : null;
    }

    private static Long longOrNull(com.fasterxml.jackson.databind.JsonNode n, String f) {
        var v = n.get(f);
        return v != null && v.isNumber() ? v.longValue() : null;
    }

    private static Double numOrNull(com.fasterxml.jackson.databind.JsonNode n, String f) {
        var v = n.get(f);
        return v != null && v.isNumber() ? v.doubleValue() : null;
    }
}
