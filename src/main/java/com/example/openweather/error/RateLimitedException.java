package com.example.openweather.error;

public class RateLimitedException extends WeatherSdkException {
    public RateLimitedException(String message) { super(message); }
}
