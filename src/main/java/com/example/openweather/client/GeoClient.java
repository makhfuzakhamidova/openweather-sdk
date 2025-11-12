package com.example.openweather.client;

import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.error.CityNotFoundException;
import com.example.openweather.error.ParsingException;
import com.example.openweather.util.Json;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * GeoClient — работа с OpenWeather Geocoding API:
 *  - /geo/1.0/direct?q=...&limit=1&lang=...&appid=...
 * Возвращает первый найденный результат (имя, широта, долгота, страна, штат).
 */
public final class GeoClient {
    private final String baseUrl;
    private final String apiKey;
    private final HttpExecutor http;

    /** Результат геокодинга первого найденного города. */
    public static final class Geo {
        private final String name;
        private final double lat;
        private final double lon;
        private final String country;
        private final String state;

        public Geo(String name, double lat, double lon, String country, String state) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
            this.country = country;
            this.state = state;
        }
        public String name()    { return name; }
        public double lat()     { return lat; }
        public double lon()     { return lon; }
        public String country() { return country; }
        public String state()   { return state; }
    }

    public GeoClient(String baseUrl, String apiKey, HttpExecutor http) {
        if (apiKey == null || apiKey.isBlank()) throw new IllegalArgumentException("apiKey must not be blank");
        if (baseUrl == null || baseUrl.isBlank()) throw new IllegalArgumentException("baseUrl must not be blank");
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.http = http;
    }

    /**
     * Геокодирует название города и возвращает первый результат (limit=1).
     * @param city  строка поиска
     * @param lang  локаль для текстовых полей ("en", "ru", "pt-BR" и т.д.), может быть null/пустая
     */
    public Geo geocodeFirst(String city, String lang) throws WeatherSdkException {
        if (city == null || city.isBlank()) {
            throw new IllegalArgumentException("City must not be blank");
        }
        String q   = URLEncoder.encode(city, StandardCharsets.UTF_8);
        String lng = (lang == null || lang.isBlank()) ? "en" : URLEncoder.encode(lang, StandardCharsets.UTF_8);

        String url = baseUrl + "/geo/1.0/direct?q=" + q + "&limit=1&lang=" + lng + "&appid=" + apiKey;

        String body = http.getJson(url); // здесь уже типизированные HTTP-ошибки
        try {
            var arr = Json.mapper().readTree(body);
            if (!arr.isArray() || arr.isEmpty()) {
                throw new CityNotFoundException("No locations found for city: " + city);
            }
            var n = arr.get(0);
            String name    = textOrNull(n, "name");
            Double lat     = numOrNull(n, "lat");
            Double lon     = numOrNull(n, "lon");
            String country = textOrNull(n, "country");
            String state   = textOrNull(n, "state");
            if (lat == null || lon == null) {
                throw new ParsingException("Geocoding result missing lat/lon for city: " + city, null);
            }
            return new Geo(name, lat, lon, country, state);
        } catch (WeatherSdkException e) {
            throw e; // пробрасываем типизированные ошибки от HttpExecutor
        } catch (Exception e) {
            throw new ParsingException("Failed to parse geocoding response", e);
        }
    }

    private static String textOrNull(com.fasterxml.jackson.databind.JsonNode n, String f) {
        var v = n.get(f);
        return v != null && !v.isNull() ? v.asText() : null;
    }

    private static Double numOrNull(com.fasterxml.jackson.databind.JsonNode n, String f) {
        var v = n.get(f);
        return v != null && v.isNumber() ? v.doubleValue() : null;
    }
}
