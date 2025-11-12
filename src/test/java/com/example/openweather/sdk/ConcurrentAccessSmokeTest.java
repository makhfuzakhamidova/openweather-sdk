package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет потокобезопасность SDK при одновременных запросах к одному и тому же городу.
 */
class ConcurrentAccessSmokeTest {

    /**
     * Одновременно запускаем несколько запросов к {@link WeatherSdk#getCurrentWeather(String)} и убеждаемся,
     * что ответы корректны и без исключений. Старт выравниваем через барьер, чтобы создать реальную конкуренцию.
     */
    @Test
    void parallelRequestsDoNotCrash() throws Exception {
        var srv = LocalStub.server(exchange -> {
            if ("/geo/1.0/direct".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  [ {"name":"City","lat":1.0,"lon":2.0} ]
                """);
            } else if ("/data/2.5/weather".equals(exchange.getRequestURI().getPath())) {
                LocalStub.respondJson(exchange, 200, """
                  {"weather":[{"main":"Clouds","description":"ok"}],
                   "main":{"temp":280,"feels_like":279},
                   "visibility":10000,"wind":{"speed":1.0},
                   "dt":1,"sys":{"sunrise":1,"sunset":2},
                   "timezone":0,"name":"X"}
                """);
            } else {
                LocalStub.respondJson(exchange, 404, "{\"message\":\"not found\"}");
            }
        });

        try {
            var cfg = WeatherConfig.builder("KEY-CNC", WeatherMode.ON_DEMAND)
                    .clientFactory(() -> new OpenWeatherClient("KEY-CNC", srv.baseUrl()))
                    .build();
            var sdk = WeatherSdk.getInstance(cfg);

            int n = 10;
            ExecutorService pool = Executors.newFixedThreadPool(4);
            CountDownLatch startGate = new CountDownLatch(1);
            List<Callable<String>> tasks = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                tasks.add(() -> {
                    // ждём единого старта, чтобы создать конкуренцию на общий кэш и клиента
                    startGate.await();
                    return sdk.getCurrentWeather("City").name();
                });
            }

            // Запускаем и одновременно “открываем ворота”
            List<Future<String>> futures = new ArrayList<>(tasks.size());
            for (Callable<String> t : tasks) futures.add(pool.submit(t));
            startGate.countDown();

            for (Future<String> f : futures) {
                assertEquals("X", f.get(5, TimeUnit.SECONDS));
            }

            // корректное завершение пула
            pool.shutdown();
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS), "thread pool did not terminate in time");

            WeatherSdk.delete("KEY-CNC");
        } finally {
            srv.stop();
        }
    }
}
