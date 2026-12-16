package com.lightz.core.overview

import com.lightz.core.storage.KeyValueStore
import com.lightz.core.storage.NetworkClient
import kotlinx.coroutines.CancellationException

enum class WeatherCity(val label: String, internal val latitude: Double, internal val longitude: Double) {
    ZHENGZHOU("郑州", 34.75, 113.63),
    LUOYANG("洛阳", 34.62, 112.45),
    KAIFENG("开封", 34.80, 114.31),
    XINXIANG("新乡", 35.30, 113.93),
    XUCHANG("许昌", 34.04, 113.85),
    NANYANG("南阳", 32.99, 112.53),
}

class CalendarFeeds(private val network: NetworkClient, private val preferences: KeyValueStore) {
    private val cityKey = "overview.weather.city"

    suspend fun city(): WeatherCity {
        val saved = preferences.getString(cityKey)
        return WeatherCity.entries.firstOrNull { it.name == saved } ?: WeatherCity.ZHENGZHOU
    }

    suspend fun weather(selected: WeatherCity? = null): Weather? {
        val location = selected ?: city()
        if (selected != null) preferences.putString(cityKey, selected.name)
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}" +
            "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min" +
            "&forecast_days=1&timezone=Asia%2FShanghai&temperature_unit=celsius"
        return fetch(url)?.let(WeatherFeed::parse)
    }

    suspend fun holidays(year: Int): List<HolidayDay>? {
        if (year !in 1000..9999) return null
        val json = fetch("https://timor.tech/api/holiday/year/$year") ?: return null
        return HolidayFeed.parse(json, year).takeIf { it.isNotEmpty() }
    }

    private suspend fun fetch(url: String): String? = try {
        network.get(url, mapOf("Accept" to "application/json")).takeIf { it.status == 200 }?.body
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}
