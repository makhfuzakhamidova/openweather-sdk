package com.example.openweather.support;

import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.cache.WeatherCache;
import com.example.openweather.poller.WeatherPoller;
import com.example.openweather.sdk.WeatherSdk;

/**
 * Мини-хелперы для тестов: доступ к приватным полям WeatherSdk через reflection.
 * Используется только в тестах, чтобы не «пробивать» публичный API SDK.
 */
public final class SdkTestAccess {
    private SdkTestAccess() {}

    public static OpenWeatherClient getClient(WeatherSdk sdk) throws Exception {
        var f = WeatherSdk.class.getDeclaredField("client");
        f.setAccessible(true);
        return (OpenWeatherClient) f.get(sdk);
    }

    public static WeatherCache getCache(WeatherSdk sdk) throws Exception {
        var f = WeatherSdk.class.getDeclaredField("cache");
        f.setAccessible(true);
        return (WeatherCache) f.get(sdk);
    }

    public static WeatherPoller getPoller(WeatherSdk sdk) throws Exception {
        var f = WeatherSdk.class.getDeclaredField("poller");
        f.setAccessible(true);
        return (WeatherPoller) f.get(sdk);
    }

    public static void setPoller(WeatherSdk sdk, WeatherPoller poller) throws Exception {
        var f = WeatherSdk.class.getDeclaredField("poller");
        f.setAccessible(true);
        f.set(sdk, poller);
    }

    public static void setClient(WeatherSdk sdk, OpenWeatherClient client) throws Exception {
        var f = WeatherSdk.class.getDeclaredField("client");
        f.setAccessible(true);
        f.set(sdk, client);
    }
}
