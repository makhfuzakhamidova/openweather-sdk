package com.example.openweather.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.function.Consumer;

/**
 * Универсальный локальный HTTP-стаб для тестов клиента.
 * Поднимает HttpServer на рандомном порту и отдаёт фиксированный/кастомный ответ.
 * Поддерживает оба пути:
 *   - /geo/1.0/direct
 *   - /data/2.5/weather
 */
public final class LocalStub {
    private final HttpServer server;
    private final String baseUrl;

    private LocalStub(HttpServer s) {
        this.server = s;
        this.baseUrl = "http://127.0.0.1:" + s.getAddress().getPort();
    }

    /**
     * Сервер, который на ЛЮБОЙ запрос (geo или weather) отдаёт один и тот же статус/тело.
     * Удобно для тестов 401/битого JSON.
     */
    public static LocalStub server(int status, String body) throws Exception {
        var s = HttpServer.create(new InetSocketAddress(0), 0);
        s.createContext("/geo/1.0/direct", ex -> respondJson(ex, status, body));
        s.createContext("/data/2.5/weather", ex -> respondJson(ex, status, body));
        s.start();
        return new LocalStub(s);
    }

    /**
     * Успешный сценарий: сначала geo -> координаты, затем weather -> погода.
     */
    public static LocalStub serverOkFixed() throws Exception {
        var s = HttpServer.create(new InetSocketAddress(0), 0);

        s.createContext("/geo/1.0/direct", ex -> respondJson(ex, 200, """
          [
            {"name":"X","lat":10.0,"lon":20.0,"country":"RU","state":"N/A"}
          ]"""));

        s.createContext("/data/2.5/weather", ex -> respondJson(ex, 200, """
          {"weather":[{"main":"Clouds","description":"ok"}],
           "main":{"temp":280,"feels_like":279},"visibility":10000,
           "wind":{"speed":1.0},"dt":1,"sys":{"sunrise":1,"sunset":2},
           "timezone":0,"name":"X"}"""));

        s.start();
        return new LocalStub(s);
    }

    /**
     * Сервер с произвольным обработчиком: контекст "/" ловит любой путь.
     * Внутри handler можно ветвиться по exchange.getRequestURI().getPath().
     */
    public static LocalStub server(Consumer<HttpExchange> handler) throws Exception {
        var s = HttpServer.create(new InetSocketAddress(0), 0);
        s.createContext("/", ex -> {
            try {
                handler.accept(ex);
            } catch (Exception e) {
                respondJson(ex, 500, "{\"message\":\"test handler error\"}");
            }
        });
        s.start();
        return new LocalStub(s);
    }

    public String baseUrl() { return baseUrl; }

    public void stop() { if (server != null) server.stop(0); }

    public static void respondJson(HttpExchange exchange, int status, String body) {
        try {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static void respondText(HttpExchange exchange, int status, String body) {
        try {
            exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
            byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Комбинированный сервер для сценария geo -> weather.
     * На /geo/1.0/direct всегда возвращает фиксированные координаты (lat=1.0, lon=2.0, name="City").
     * На /data/2.5/weather вызывает переданный обработчик.
     * Удобно для тестов поллинга, ретраев и т.д.
     */
    public static LocalStub serverGeoThenWeather(java.util.function.Consumer<HttpExchange> weatherHandler) throws Exception {
        var s = HttpServer.create(new InetSocketAddress(0), 0);

        // Геокодинг всегда один и тот же
        s.createContext("/geo/1.0/direct", ex -> respondJson(ex, 200, """
      [
        {"name":"City","lat":1.0,"lon":2.0}
      ]"""));

        // Погода обрабатывается через пользовательский Consumer
        s.createContext("/data/2.5/weather", ex -> {
            try {
                weatherHandler.accept(ex);
            } catch (Exception e) {
                respondJson(ex, 500, "{\"message\":\"test handler error\"}");
            }
        });

        s.start();
        return new LocalStub(s);
    }

    /**
     * geo -> фиксированные координаты; weather -> фиксированный JSON.
     * Удобно для простых happy-path тестов.
     */
    public static LocalStub serverGeoThenWeatherFixed(String weatherJson) throws Exception {
        return serverGeoThenWeather(ex -> respondJson(ex, 200, weatherJson));
    }

    /**
     * geo -> фиксированные координаты; weather -> ответ зависит от номера запроса.
     * Например, для поллинга: сначала speed=1.0, потом 3.5.
     */
    public static LocalStub serverGeoThenWeatherFlaky(java.util.function.IntFunction<String> weatherJsonByCall) throws Exception {
        var s = HttpServer.create(new InetSocketAddress(0), 0);
        java.util.concurrent.atomic.AtomicInteger counter = new java.util.concurrent.atomic.AtomicInteger(0);

        s.createContext("/geo/1.0/direct", ex -> respondJson(ex, 200, """
      [
        {"name":"City","lat":1.0,"lon":2.0}
      ]"""));

        s.createContext("/data/2.5/weather", ex -> {
            try {
                int n = counter.getAndIncrement();
                String body = weatherJsonByCall.apply(n);
                respondJson(ex, 200, body);
            } catch (Exception e) {
                respondJson(ex, 500, "{\"message\":\"test handler error\"}");
            }
        });

        s.start();
        return new LocalStub(s);
    }
}
