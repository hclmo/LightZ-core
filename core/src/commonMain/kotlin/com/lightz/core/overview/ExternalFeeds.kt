package com.lightz.core.overview

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.*
import kotlin.math.roundToInt

private fun String.rootObject() = runCatching { Json.parseToJsonElement(this) as? JsonObject }.getOrNull()
private fun JsonElement?.number() = (this as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull
private fun JsonElement?.string() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

data class HolidayDay(val date: LocalDate, val name: String, val isOff: Boolean)

/** timor.tech 年历 JSON 的纯解析。无数据时不推断停课。 */
object HolidayFeed {
    fun parse(json: String, year: Int): List<HolidayDay> {
        val root = json.rootObject() ?: return emptyList()
        if ("code" in root && root["code"].number() != 0.0) return emptyList()
        val holidays = root["holiday"] as? JsonObject ?: return emptyList()
        return holidays.mapNotNull { (key, value) ->
            val item = value as? JsonObject ?: return@mapNotNull null
            val date = runCatching { LocalDate.parse("$year-$key") }.getOrNull() ?: return@mapNotNull null
            if ("date" in item && item["date"].string() != date.toString()) return@mapNotNull null
            val name = item["name"].string()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val off = (item["holiday"] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull
                ?: return@mapNotNull null
            HolidayDay(date, name, off)
        }.sortedBy { it.date }
    }
}

object WeatherFeed {
    fun parse(json: String): Weather? {
        val root = json.rootObject() ?: return null
        if ("error" in root && root["error"] != JsonPrimitive(false)) return null
        val snapshot = root["current"] as? JsonObject ?: return null
        val daily = root["daily"] as? JsonObject ?: return null
        val current = snapshot["temperature_2m"].number() ?: return null
        val high = (daily["temperature_2m_max"] as? JsonArray)?.firstOrNull().number() ?: return null
        val low = (daily["temperature_2m_min"] as? JsonArray)?.firstOrNull().number() ?: return null
        if (low > high || listOf(current, high, low).any { it !in -100.0..70.0 }) return null
        val code = (snapshot["weather_code"] as? JsonPrimitive)?.intOrNull
        return Weather(
            currentTemp = "${current.roundToInt()}°",
            high = "${high.roundToInt()}°",
            low = "${low.roundToInt()}°",
            text = weatherText(code),
        )
    }

    fun weatherText(code: Int?): String = when (code) {
        0 -> "晴"
        1, 2, 3 -> "多云"
        45, 48 -> "雾"
        56, 57, 66, 67 -> "冻雨"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "雨"
        71, 73, 75, 77, 85, 86 -> "雪"
        95, 96, 99 -> "雷雨"
        else -> "天气"
    }
}
