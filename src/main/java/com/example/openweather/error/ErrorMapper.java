package com.example.openweather.error;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Унифицированный маппинг HTTP-статусов в исключения SDK.
 * Особый случай: 404 от /geo/1.0/direct или /data/2.5/weather трактуем как CityNotFoundException,
 * даже если сервер прислал лишь "not found".
 */
public final class ErrorMapper {
    private static final ObjectMapper M = new ObjectMapper();

    private ErrorMapper() {}

    static String extractMessage(String body) {
        if (body == null || body.isBlank()) return "";
        try {
            JsonNode n = M.readTree(body);
            if (n.has("message")) return n.get("message").asText();
            if (n.has("error"))   return n.get("error").asText();
        } catch (Exception ignored) {}
        return "";
    }

    private static String orFallback(String msg, String fallback) {
        return (msg == null || msg.isBlank()) ? fallback : msg;
    }

    public static WeatherSdkException fromHttp(int status, String body, String context) {
        final String msg = extractMessage(body);
        final String lc  = (msg == null) ? "" : msg.toLowerCase();

        // распознаём «знакомые» пути, если они присутствуют в контексте "GET <url>"
        final boolean isGeoOrWeather =
                context != null && (
                        context.contains("/geo/1.0/direct") ||
                                context.contains("/data/2.5/weather")
                );

        return switch (status) {
            case 401 -> new InvalidApiKeyException(orFallback(msg, "Invalid API key"));
            case 404 -> {
                // 404 от geo/weather — это «город не найден», даже если текст просто "not found"
                if (isGeoOrWeather || lc.contains("city not found") || lc.contains("city")) {
                    yield new CityNotFoundException(orFallback(msg, "City not found"));
                }
                // неожиданный 404 на других путях — общий HTTP-эксепшн
                yield new HttpErrorException(status, orFallback(msg, context), body);
                // неожиданный 404 на других путях — общий HTTP-эксепшн
            }
            case 429 -> new RateLimitedException(orFallback(msg, "Rate limit exceeded"));
            default ->
                // 5xx и прочее → общий HTTP-эксепшн (сохраняем тело для диагностики)
                    new HttpErrorException(status, orFallback(msg, context), body);
        };
    }
}
