package com.example.openweather.sdk;

/**
 * Режим работы SDK:
 *  ON_DEMAND — запрашиваем данные только при запросах пользователя
 *  POLLING   — периодически обновляем данные в фоне (ноль задержки при запросе)
 */

public enum WeatherMode { ON_DEMAND, POLLING }