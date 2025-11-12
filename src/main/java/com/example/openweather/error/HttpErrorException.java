package com.example.openweather.error;

public class HttpErrorException extends WeatherSdkException {
    private final int statusCode;
    private final String responseBody;

    public HttpErrorException(int statusCode, String message, String responseBody) {
        super("HTTP " + statusCode + (message == null || message.isBlank() ? "" : " - " + message));
        this.statusCode = statusCode;
        this.responseBody = responseBody;
    }

    public int statusCode() {
        return statusCode;
    }

    public String responseBody() {
        return responseBody;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(getClass().getSimpleName()).append(": ").append(getMessage());
        if (responseBody != null && !responseBody.isBlank()) {
            sb.append(" [body=").append(responseBody).append(']');
        }
        return sb.toString();
    }
}
