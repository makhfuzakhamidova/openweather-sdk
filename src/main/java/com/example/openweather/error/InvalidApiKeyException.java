package com.example.openweather.error;

public class InvalidApiKeyException extends WeatherSdkException {
    public InvalidApiKeyException(String message) { super(message); }
}
