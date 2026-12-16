package com.lightz.core.overview

import kotlinx.datetime.LocalDate

data class HolidayDay(val date: LocalDate, val name: String, val isOff: Boolean)

/** timor.tech 年历 JSON 的纯解析。无数据时不推断停课。 */
object HolidayFeed {
    fun parse(json: String, year: Int): List<HolidayDay> {
        val holiday = Regex(""""holiday"\s*:\s*\{""").find(json) ?: return emptyList()
        val body = json.substring(holiday.range.last)
        val out = mutableListOf<HolidayDay>()
        Regex(""""(\d{2}-\d{2})"\s*:\s*\{([^{}]*)\}""").findAll(body).forEach { match ->
            val monthDay = match.groupValues[1]
            val objectText = match.groupValues[2]
            val name = Regex(""""name"\s*:\s*"([^"]+)"""").find(objectText)?.groupValues?.get(1) ?: return@forEach
            val off = Regex(""""holiday"\s*:\s*(true|false)""").find(objectText)?.groupValues?.get(1) == "true"
            val date = runCatching {
                LocalDate(year, monthDay.substring(0, 2).toInt(), monthDay.substring(3, 5).toInt())
            }.getOrNull() ?: return@forEach
            out += HolidayDay(date, name, off)
        }
        return out
    }
}

object WeatherFeed {
    fun parse(json: String): Weather? {
        val current = Regex(""""temperature_2m"\s*:\s*(-?\d+(?:\.\d+)?)""").find(json)?.groupValues?.get(1) ?: return null
        val high = Regex(""""temperature_2m_max"\s*:\s*\[\s*(-?\d+(?:\.\d+)?)""").find(json)?.groupValues?.get(1) ?: return null
        val low = Regex(""""temperature_2m_min"\s*:\s*\[\s*(-?\d+(?:\.\d+)?)""").find(json)?.groupValues?.get(1) ?: return null
        val code = Regex(""""weather_code"\s*:\s*(-?\d+)""").find(json)?.groupValues?.get(1)?.toIntOrNull()
        return Weather(
            currentTemp = current.substringBefore('.') + "°",
            high = high.substringBefore('.') + "°",
            low = low.substringBefore('.') + "°",
            text = weatherText(code),
        )
    }

    fun weatherText(code: Int?): String = when (code) {
        0 -> "晴"
        1, 2, 3 -> "多云"
        45, 48 -> "雾"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "雨"
        71, 73, 75, 77, 85, 86 -> "雪"
        95, 96, 99 -> "雷雨"
        else -> "天气"
    }
}
