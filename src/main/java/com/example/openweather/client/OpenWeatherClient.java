package com.example.openweather.client;

import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.model.WeatherResponse;

import java.time.Duration;

/**
 * OpenWeatherClient (facade):
 * - создаёт под-клиенты (GeoClient, CurrentWeatherClient) и общий HttpExecutor
 * - координирует вызовы: geocodeFirst(city) -> fetchByCoords(lat,lon)
 * - пробрасывает units/lang в запросы
 */
public final class OpenWeatherClient {

    private final String apiKey;
    private final String baseUrl;
    private final String unitsParam; // "standard"/"metric"/"imperial"
    private final String langParam;  // "en"/"ru"/...

    private final HttpExecutor http;
    private final GeoClient geoClient;
    private final CurrentWeatherClient weatherClient;

    /**
     * Прод-конструктор с дефолтным baseUrl и units/lang.
     */
    public OpenWeatherClient(String apiKey, Duration timeout, int maxRetries, Duration backoffInitial, Duration backoffMax, double backoffMultiplier, boolean backoffJitter, String userAgent, String unitsParam, String langParam) {
        this(apiKey, "https://api.openweathermap.org", timeout, maxRetries, backoffInitial, backoffMax, backoffMultiplier, backoffJitter, userAgent, unitsParam, langParam);
    }

    /**
     * Упрощённый конструктор для тестов/кастомного baseUrl (по умолчанию standard+en).
     */
    public OpenWeatherClient(String apiKey, String baseUrl) {
        this(apiKey, baseUrl, Duration.ofSeconds(15), 0, Duration.ofMillis(1), Duration.ofMillis(1), 1.0, false, "OpenWeather-SDK/1.0", "standard", "en");
    }

    /**
     * Конструктор без units/lang (использует стандартные значения).
     */
    public OpenWeatherClient(String apiKey, String baseUrl, Duration timeout, int maxRetries, Duration backoffInitial, Duration backoffMax, double backoffMultiplier, boolean backoffJitter, String userAgent) {
        this(apiKey, baseUrl, timeout, maxRetries, backoffInitial, backoffMax, backoffMultiplier, backoffJitter, userAgent, "standard", "en");
    }

    /**
     * Полный конструктор.
     */
    public OpenWeatherClient(String apiKey, String baseUrl, Duration timeout, int maxRetries, Duration backoffInitial, Duration backoffMax, double backoffMultiplier, boolean backoffJitter, String userAgent, String unitsParam, String langParam) {
        if (apiKey == null || apiKey.isBlank()) throw new IllegalArgumentException("apiKey must not be blank");
        if (baseUrl == null || baseUrl.isBlank()) throw new IllegalArgumentException("baseUrl must not be blank");

        this.apiKey = apiKey;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.unitsParam = normalizeUnits(unitsParam);
        this.langParam = normalizeLang(langParam);

        String ua = (userAgent == null || userAgent.isBlank()) ? "OpenWeather-SDK/1.0" : userAgent;

        this.http = new HttpExecutor(timeout, maxRetries, backoffInitial, backoffMax, backoffMultiplier, backoffJitter, ua);
        this.geoClient = new GeoClient(this.baseUrl, this.apiKey, this.http);
        this.weatherClient = new CurrentWeatherClient(this.baseUrl, this.apiKey, this.http);
    }

    /**
     * Публичный API: получить текущую погоду по названию города.
     */
    public WeatherResponse fetchByCity(String city) throws WeatherSdkException {
        var g = geoClient.geocodeFirst(city, langParam);
        return weatherClient.fetchByCoords(g.lat(), g.lon(), g.name(), unitsParam, langParam);
    }

    public String baseUrl() { return this.baseUrl; }

    private static String normalizeUnits(String u) {
        if (u == null || u.isBlank()) return "standard";
        return switch (u) {
            case "standard", "metric", "imperial" -> u;
            default -> throw new IllegalArgumentException("Unsupported units: " + u);
        };
    }

    private static String normalizeLang(String l) {
        return (l == null || l.isBlank()) ? "en" : l;
    }
}
