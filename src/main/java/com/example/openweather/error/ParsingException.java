package com.example.openweather.error;

public class ParsingException extends WeatherSdkException {
    public ParsingException(String message, Throwable cause) { super(message, cause); }
}
