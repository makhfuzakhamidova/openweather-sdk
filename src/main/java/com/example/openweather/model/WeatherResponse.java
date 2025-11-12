package com.example.openweather.model;

/**
 * DTO-ответ SDK.
 * Приводит OpenWeather JSON к единому формату из задания:
 *  weather.main, weather.description, temperature.temp, и т.д.
 * Использует Java record — immutable и удобный для сериализации.
 */

public record WeatherResponse(
        Weather weather,
        Temperature temperature,
        Integer visibility,
        Wind wind,
        Long datetime,
        Sys sys,
        Integer timezone,
        String name
) {
    public record Weather(String main, String description) {}
    public record Temperature(Double temp, Double feels_like) {}
    public record Wind(Double speed) {}
    public record Sys(Long sunrise, Long sunset) {}
}