package com.example.openweather.poller;

import com.example.openweather.cache.InMemoryCache;
import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.support.LocalStub;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

 /**
  * Поллер должен создавать поток через переданный ThreadFactory.
  */
public class WeatherPollerThreadFactoryTest {

    @Test
    void usesProvidedThreadFactory() throws Exception {
        var created = new AtomicReference<Thread>();
        ThreadFactory tf = r -> {
            Thread t = new Thread(r, "custom-poller-01");
            t.setDaemon(true);
            created.set(t);
            return t;
        };

        var srv = LocalStub.serverOkFixed();
        try {
            var client = new OpenWeatherClient("K", srv.baseUrl());
            var cache  = new InMemoryCache(10, Duration.ofMinutes(10));

            var poller = new WeatherPoller(
                    client, cache,
                    Duration.ofMillis(150),
                    Duration.ofSeconds(1),
                    Duration.ofMillis(100),
                    Duration.ofMillis(400),
                    2.0,
                    tf                               // <- проверяем, что используется
            );

            Thread.sleep(250); // даём стартовать

            Thread t = created.get();
            assertNotNull(t, "ThreadFactory должен быть вызван");
            assertTrue(t.getName().startsWith("custom-poller-"), "Unexpected name: " + t.getName());
            assertTrue(t.isDaemon(), "Поток должен быть демоном, как задано фабрикой");

            poller.close();
            Thread.sleep(200);
            assertFalse(t.isAlive(), "Поток поллера должен завершиться после close()");
        } finally {
            srv.stop();
        }
    }
}
