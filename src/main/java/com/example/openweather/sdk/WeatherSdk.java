package com.example.openweather.sdk;

import com.example.openweather.error.WeatherSdkException;
import com.example.openweather.cache.InMemoryCache;
import com.example.openweather.cache.WeatherCache;
import com.example.openweather.client.OpenWeatherClient;
import com.example.openweather.model.WeatherResponse;
import com.example.openweather.poller.WeatherPoller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Главный фасад SDK:
 * - хранит один инстанс на API-ключ
 * - кэш + режимы
 * - управляет поллером
 * - поддерживает DI клиента (через WeatherConfig.clientFactory())
 * - НОРМАЛИЗУЕТ ключ города для кэша (trim + collapse whitespace + toLowerCase)
 */
public final class WeatherSdk implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(WeatherSdk.class);

    // ==== Registry: один экземпляр на apiKey ====
    private static final ConcurrentMap<String, WeatherSdk> REGISTRY = new ConcurrentHashMap<>();

    public static WeatherSdk getInstance(WeatherConfig cfg) throws WeatherSdkException {
        Objects.requireNonNull(cfg);
        try {
            return REGISTRY.compute(cfg.apiKey(), (k, existing) -> {
                if (existing == null) {
                    return new WeatherSdk(cfg);
                }
                if (existing.mode != cfg.mode()) {
                    throw new RuntimeException("Instance for this API key already exists with mode " + existing.mode() +
                            ". Delete it first via WeatherSdk.delete(apiKey).");
                }
                return existing;
            });
        } catch (RuntimeException re) {
            if (re.getCause() instanceof WeatherSdkException wse) throw wse;
            throw new WeatherSdkException(re.getMessage(), re);
        }
    }

    public static void delete(String apiKey) {
        var sdk = REGISTRY.remove(apiKey);
        if (sdk != null) {
            try {
                sdk.close();
            } catch (Exception ignored) {
            }
            log.info("SDK instance deleted for key.");
        }
    }

    // ==== Instance ====
    private final String apiKey;
    private final WeatherMode mode;
    private final WeatherCache cache;

    // Заменяемые поля (для тестов через clientFactory)
    private final OpenWeatherClient client;
    private WeatherPoller poller;

    private WeatherSdk(WeatherConfig cfg) {
        this.apiKey = cfg.apiKey();
        this.mode = cfg.mode();

        this.cache = new InMemoryCache(cfg.maxCities(), cfg.ttl());

        // DI клиента: если есть фабрика — используем её; иначе создаём дефолтный с параметрами cfg
        if (cfg.clientFactory() != null) {
            // Берём клиент из фабрики (например, чтобы получить baseUrl),
            // но полностью задаём сетевые и локализационные параметры из cfg.
            OpenWeatherClient raw = Objects.requireNonNull(cfg.clientFactory().get(), "clientFactory returned null");
            this.client = new OpenWeatherClient(
                    cfg.apiKey(),
                    raw.baseUrl(),
                    cfg.requestTimeout(), cfg.maxRetries(),
                    cfg.backoffInitial(), cfg.backoffMax(),
                    cfg.backoffMultiplier(), cfg.backoffJitter(),
                    cfg.userAgent(),
                    cfg.units().param(),
                    cfg.lang()
            );
        } else {
            this.client = new OpenWeatherClient(
                    cfg.apiKey(),
                    cfg.requestTimeout(), cfg.maxRetries(),
                    cfg.backoffInitial(), cfg.backoffMax(),
                    cfg.backoffMultiplier(), cfg.backoffJitter(),
                    cfg.userAgent(),
                    cfg.units().param(),
                    cfg.lang()
            );
        }

        if (mode == WeatherMode.POLLING) {
            this.poller = new WeatherPoller(
                    client,
                    cache,
                    cfg.pollingInterval(),
                    cfg.pollerFreshSkipWindow(),
                    cfg.pollerBackoffInitial(),
                    cfg.pollerBackoffMax(),
                    cfg.pollerBackoffMultiplier(),
                    cfg.pollerThreadFactory()
            );
        }


        log.info("WeatherSdk initialized: mode={}, ttl={}, maxCities={}", mode, cfg.ttl(), cfg.maxCities());
    }

    public WeatherResponse getCurrentWeather(String city) throws WeatherSdkException {
        if (city == null || city.isBlank()) throw new WeatherSdkException("City name must not be blank");

        // Нормализуем ключ для кэша (но к API пойдём с аккуратно подчищенной строкой — без лишних пробелов)
        String cacheKey = normalizeCityKey(city);

        var cached = cache.get(cacheKey);
        if (cached.isPresent()) {
            log.debug("Cache HIT city='{}' (key='{}')", city, cacheKey);
            return cached.get().response();
        }
        log.debug("Cache MISS city='{}' (key='{}')", city, cacheKey);

        var fresh = client.fetchByCity(cacheKey);
        // В ответе уже есть каноническое имя из API; в кэше ключ остаётся нормализованным.
        cache.put(cacheKey, fresh);
        return fresh;
    }

    @Override
    public void close() {
        if (poller != null) try {
            poller.close();
        } catch (Exception ignored) {
        }
        log.info("WeatherSdk closed.");
    }

    public String apiKey() { return apiKey; }
    public WeatherMode mode() { return mode; }

    static String normalizeCityKey(String s) {
        // trim + collapse whitespace + lower
        String t = s.trim().replaceAll("\\s+", " ");
        return t.toLowerCase(java.util.Locale.ROOT);
    }
}
