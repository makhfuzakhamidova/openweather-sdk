# ☀️ OpenWeather SDK (Java 21)

A lightweight, production-ready SDK for accessing the [OpenWeather API](https://openweathermap.org/api).  
It allows developers to query current weather data by city name, with built-in caching, error handling, retry logic,  
and two operational modes — **On-Demand** and **Polling**.

Built in **Java 21**, focused on readability, testability, and production-grade design.

---

## 🧭 Overview

This SDK provides a clean and efficient way to access the **OpenWeather API**.  
It supports API key authentication, data caching, and both synchronous and background update modes.

---

## ⚙️ Key Features

- 🔑 **API key–based authentication**  
- 🌍 **Fetch current weather** for any city by name  
- 🗃️ **Local cache** with TTL (10 min) and LRU (max 10 cities)  
- 🕹️ **Two modes of operation:**  
  - `ON_DEMAND`: updates only when requested  
  - `POLLING`: background auto-refresh every N seconds
- 💡 **Fresh-skip window** — skips polling if data was recently updated
- ⚡ **Thread-safe singleton** per API key (`delete(apiKey)` supported)  
- 🧩 **Dependency-injectable client** (for testing or custom extensions)  
- 🔁 **Retry & backoff** with exponential delay and optional jitter  
- 🧾 **Structured JSON response** matching OpenWeather format  
- 🪵 **SLF4J logging**  
- 🧪 **Comprehensive test suite** (JaCoCo 80 % lines / 66 % branches)

---

## 🧩 Architecture

```mermaid
graph TD
  A[WeatherSdk (facade)] --> B[OpenWeatherClient (HTTP)]
  A --> C[WeatherCache (InMemoryCache)]
  A --> D[WeatherPoller]
  B --> E[(OpenWeather API)]
  D --> B
  D --> C

  subgraph SDK
    A
    B
    C
    D
  end
```

### Main Components

| Component | Responsibility |
|------------|----------------|
| **WeatherSdk** | Public facade — manages cache, poller and client lifecycle |
| **OpenWeatherClient** | Low-level HTTP communication & JSON parsing |
| **InMemoryCache** | TTL + LRU caching mechanism |
| **WeatherPoller** | Periodic background updates |
| **WeatherConfig** | Builder-style configuration |
| **WeatherMode** | Enum: `ON_DEMAND` / `POLLING` |

---

## 🚀 Usage Example

```java
import com.example.openweather.sdk.*;

WeatherConfig config = WeatherConfig.builder("YOUR_API_KEY", WeatherMode.ON_DEMAND)
        .ttl(Duration.ofMinutes(10))
        .maxCities(10)
        .build();

WeatherSdk sdk = WeatherSdk.getInstance(config);

var weather = sdk.getCurrentWeather("Moscow");

System.out.println("Weather: " + weather.weather().main());
        System.out.println("Temperature: " + weather.temperature().temp());

// Clean up when done
        WeatherSdk.delete("YOUR_API_KEY");
```

Optional — externalize your API key in `application.properties`:

```ini
weather.api.key=YOUR_API_KEY
weather.mode=ON_DEMAND
weather.units=metric
weather.lang=en
```

# ⚙️ Optional parameters (advanced)

This section lists all **advanced configuration options** supported by  
`ConfigLoader` and `WeatherConfig`.  
All parameters are **optional** — only `weather.api.key` and `weather.mode` are required.

---

| Property | Default | Description |
|-----------|----------|-------------|
| `weather.api.key` | — | Your OpenWeather API key. |
| `weather.mode` | `ON_DEMAND` | SDK mode: `ON_DEMAND` — requests only on demand; `POLLING` — background refresh. |
| `weather.units` | `standard` | Measurement units (`standard`, `metric`, `imperial`). |
| `weather.lang` | `en` | Response language (`en`, `ru`, `de`, `fr`, etc.). |
| `weather.ttl` | `PT10M` | Cache lifetime (ISO-8601 duration, e.g. `PT10M` = 10 minutes). |
| `weather.maxCities` | `10` | Maximum number of cached cities (LRU eviction). |
| `weather.pollingInterval` | `PT60S` | Polling period for background updates (applies in POLLING mode). |
| `poller.freshSkipWindow` | `PT30S` | Interval during which recently updated cities are skipped by the poller. |
| `poller.backoffInitial` | `PT5S` | Initial backoff delay after transient poller errors. |
| `poller.backoffMax` | `PT5M` | Maximum backoff delay between poll attempts. |
| `poller.backoffMultiplier` | `2.0` | Exponential multiplier for poller backoff intervals. |
| `network.requestTimeout` | `PT15S` | Timeout for HTTP requests. |
| `network.maxRetries` | `2` | Maximum number of retry attempts for failed requests. |
| `network.backoffInitial` | `PT0.2S` | Initial delay before retrying failed network calls. |
| `network.backoffMax` | `PT2S` | Maximum retry delay for exponential backoff. |
| `network.backoffMultiplier` | `2.0` | Growth factor for network backoff. |
| `network.backoffJitter` | `true` | Adds random jitter to backoff to avoid request bursts. |
| `network.userAgent` | `OpenWeather-SDK/1.0 (+https://example.com)` | Custom HTTP User-Agent header. |
| `geocode.countryCode` | — | Optional filter for geocoding by country code (e.g. `US`, `RU`). |
| `geocode.limit` | `1` | Maximum number of geocoding results; SDK uses the first one. |

---

💡 *All durations can be written in [ISO-8601](https://en.wikipedia.org/wiki/ISO_8601#Durations) format — e.g. `PT10M` for 10 minutes or `PT30S` for 30 seconds.*


## 🔄 Modes of Operation

| Mode | Description |
|------|--------------|
| **ON_DEMAND** | Fetches fresh data only on explicit calls to `getCurrentWeather()` |
| **POLLING** | Keeps cache warm by auto-refreshing all stored cities every N seconds |
| **(fresh-skip)** | Prevents redundant requests if data was recently updated |

---

## 🗄️ Cache Strategy

- **TTL = 10 minutes** → prevents stale data  
- **LRU (10 entries)** → evicts least-recently used city  
- Thread-safe and tested for concurrency  
- Provides `snapshot()` for safe iteration

---

## ⚙️ Configuration Example

```java
WeatherConfig cfg = WeatherConfig.builder("API_KEY", WeatherMode.POLLING)
        .ttl(Duration.ofMinutes(10))
        .maxCities(10)
        .pollingInterval(Duration.ofSeconds(60))
        .freshSkipWindow(Duration.ofSeconds(30))
        .requestTimeout(Duration.ofSeconds(15))
        .maxRetries(2)
        .backoffInitial(Duration.ofMillis(200))
        .backoffMax(Duration.ofSeconds(2))
        .backoffMultiplier(2.0)
        .backoffJitter(true)
        .userAgent("OpenWeather-SDK/1.0")
        // for tests or mock server:
        // .clientFactory(() -> new OpenWeatherClient("API_KEY", "http://localhost:8081"))
        .build();
```

---

## ⚠️ Error Handling

All SDK errors are wrapped in `WeatherSdkException`, including:

- API responses (401 / 404 / 429 / 5xx)
- Network or timeout failures  
- Invalid configuration (blank API key or empty city)

**Example response structure:**

```json
{
  "weather": { "main": "Clouds", "description": "scattered clouds" },
  "temperature": { "temp": 278.6, "feels_like": 275.4 },
  "visibility": 10000,
  "wind": { "speed": 4.29 },
  "datetime": 1762368985,
  "sys": { "sunrise": 1762317837, "sunset": 1762350137 },
  "timezone": 10800,
  "name": "Moscow"
}
```

---

## 🧠 Design Decisions

- Immutable configuration and model records
- Thread-safe singletons (one SDK per API key)  
- Dependency Injection via `clientFactory()`
- Clear separation between HTTP, cache, poller and facade  
- Java 21 virtual threads for efficient polling  
- SLF4J logging instead of `System.out`  
- Predictable exception hierarchy 
- Fully testable architecture (no external API calls required)

---

## 🧪 Testing & Coverage

- Framework — **JUnit 5**  
- Local HTTP stub server (`HttpServer`) — no real API calls  
- **JaCoCo coverage:** 80 % lines / 66 % branches  

**Covered scenarios**

- API success and error responses (401 / 404 / 429 / 5xx) 
- Retry, timeout and User-Agent behavior  
- TTL and LRU cache expiration  
- Singleton registry and delete logic  
- Polling thread lifecycle + fresh-skip + backoff  
- DI via `clientFactory()`

Run tests and generate coverage:

```bash
mvn clean test
```
Then open `target/site/jacoco/index.html`

---

## 🛠️ Build & Run

Build SDK:

```bash
mvn clean package
```

Run demo:

```bash
mvn exec:java
```

Or with explicit main class:

```bash
mvn exec:java -Dexec.mainClass="examples.Demo"
```

---

## 🔮 Future Improvements

- Support for forecast (5-day) endpoints  
- Optional asynchronous API  
- Configurable rate-limiting  
- Integration with Spring Boot autoconfiguration  
- Publish to Maven Central

---

## 📜 Author

**Mahfuza Hamidova**  
Java Backend Engineer — Spring Boot · Camunda · BPMN · AI integrations  
📍 Remote / Europe & Central Asia  
[GitHub](https://github.com/makhfuzakhamidova) | [LinkedIn](https://linkedin.com/in/makhfuzahamidova)
