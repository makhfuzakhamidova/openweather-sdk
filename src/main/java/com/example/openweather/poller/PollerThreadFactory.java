package com.example.openweather.poller;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public final class PollerThreadFactory implements ThreadFactory {
    private final String prefix;
    private final AtomicInteger seq = new AtomicInteger(1);

    public PollerThreadFactory(String prefix) {
        this.prefix = (prefix == null || prefix.isBlank()) ? "weather-poller" : prefix;
    }

    @Override
    public Thread newThread(Runnable r) {
        Thread t = new Thread(r, prefix + "-" + seq.getAndIncrement());
        t.setDaemon(true); // важное отличие: не держит JVM
        t.setUncaughtExceptionHandler((th, ex) ->
                System.getLogger("WeatherPoller").log(System.Logger.Level.ERROR,
                        "Unhandled error in " + th.getName() + ": " + ex.getMessage(), ex));
        return t;
    }
}