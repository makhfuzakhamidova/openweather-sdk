package com.example.openweather.sdk;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SdkCustomThreadFactoryTest {

    @Test
    void pollingUsesProvidedThreadFactory() throws Exception {
        var createdThread = new AtomicReference<Thread>();
        ThreadFactory tf = r -> {
            Thread t = new Thread(r, "custom-poller-1");
            t.setDaemon(true);
            createdThread.set(t);
            return t;
        };

        var srv = LocalStub.serverGeoThenWeatherFixed("""
          {"weather":[{"main":"Clear","description":"ok"}],
           "main":{"temp":281},"wind":{"speed":2.0},
           "dt":1,"sys":{"sunrise":1,"sunset":2},
           "timezone":0,"name":"City"}""");

        try {
            var cfg = WeatherConfig.builder("KEY-TF", WeatherMode.POLLING)
                    .pollingInterval(Duration.ofMillis(200))
                    .pollerThreadFactory(tf)                                   // <-- передаём фабрику
                    .clientFactory(() -> new OpenWeatherClient("KEY-TF", srv.baseUrl()))
                    .build();

            var sdk = WeatherSdk.getInstance(cfg);

            // прогреваем кэш, чтобы поллер начал этот город опрашивать
            assertNotNull(sdk.getCurrentWeather("City"));

            // даём поллеру стартовать
            Thread.sleep(300);

            Thread t = createdThread.get();
            assertNotNull(t, "ThreadFactory should have been used to create a thread");
            assertTrue(t.getName().startsWith("custom-poller-"), "Unexpected thread name: " + t.getName());
            assertTrue(t.isDaemon(), "Poller thread should be daemon as defined in custom factory");

            // останавливаем SDK и убеждаемся, что поток завершился
            WeatherSdk.delete("KEY-TF");
            Thread.sleep(400);
            assertFalse(t.isAlive(), "Poller thread must stop after delete()");
        } finally {
            srv.stop();
        }
    }
}
