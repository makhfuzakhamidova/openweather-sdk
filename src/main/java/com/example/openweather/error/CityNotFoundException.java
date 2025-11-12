package com.example.openweather.error;

public class CityNotFoundException extends WeatherSdkException {
    public CityNotFoundException(String message) { super(message); }
}
