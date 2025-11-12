package com.example.openweather.error;

public class NetworkException extends WeatherSdkException {
    public NetworkException(String message, Throwable cause) { super(message, cause); }
}
