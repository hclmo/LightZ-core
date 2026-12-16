package com.lightz.core

import com.lightz.core.overview.CalendarFeeds
import com.lightz.core.overview.HolidayFeed
import com.lightz.core.overview.WeatherCity
import com.lightz.core.overview.WeatherFeed
import com.lightz.core.storage.KeyValueStore
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarFeedsTest {
    private val weather = """{
        "hourly":{"temperature_2m":[24]},
        "current":{"weather_code":66,"temperature_2m":-2.8},
        "daily":{"temperature_2m_min":[-7.4],"temperature_2m_max":[1.2]}
    }"""

    private val calendar = """{"code":0,"holiday":{
        "01-03":{"holiday":false,"date":"2028-01-03","name":"示例补班"},
        "01-01":{"holiday":true,"name":"示例假日"},
        "01-02":{"name":"缺少标记"},
        "01-04":{"holiday":"false","name":"类型错误"},
        "01-05":{"holiday":true,"date":"2027-01-05","name":"跨年错误"},
        "02-30":{"holiday":false,"name":"无效日期"}
    }}"""

    @Test
    fun onlyExplicitMatchingDatesAreMarked() {
        val days = HolidayFeed.parse(calendar, 2028)
        assertEquals(listOf(true, false), days.map { it.isOff })
        assertEquals(listOf(1, 3), days.map { it.date.dayOfMonth })
        assertTrue(HolidayFeed.parse(calendar.replace("\"code\":0", "\"code\":-1"), 2028).isEmpty())
        assertTrue(HolidayFeed.parse("not json", 2028).isEmpty())
    }

    @Test
    fun weatherUsesCurrentAndValidDailyRange() {
        val result = WeatherFeed.parse(weather)
        assertEquals("-3°", result?.currentTemp)
        assertEquals("冻雨", result?.text)
        assertNull(WeatherFeed.parse(weather.replace("-7.4", "null")))
        assertNull(WeatherFeed.parse(weather.replace("-7.4", "10")))
        assertNull(WeatherFeed.parse(weather.replace("current", "other")))
    }

    @Test
    fun explicitRequestsUseSavedOrSelectedCityAndRejectHttpErrors() = runTest {
        val requests = mutableListOf<String>()
        var status = 200
        val network = object : NetworkClient {
            override suspend fun get(url: String, headers: Map<String, String>): NetworkResponse {
                requests += url
                return NetworkResponse(status, if ("timor.tech" in url) calendar else weather)
            }

            override suspend fun post(url: String, body: String, headers: Map<String, String>) = error("Unexpected POST")
        }
        val preferences = object : KeyValueStore {
            var value: String? = "invalid"
            override suspend fun getString(key: String) = value
            override suspend fun putString(key: String, value: String) { this.value = value }
            override suspend fun remove(key: String) { value = null }
        }
        val feeds = CalendarFeeds(network, preferences)
        assertEquals(WeatherCity.ZHENGZHOU, feeds.city())
        assertTrue(requests.isEmpty())
        assertEquals("-3°", feeds.weather(WeatherCity.LUOYANG)?.currentTemp)
        assertEquals(WeatherCity.LUOYANG, feeds.city())
        feeds.weather()
        assertEquals(requests[0], requests[1])
        assertTrue(requests.first().startsWith("https://api.open-meteo.com/v1/forecast?latitude=34.62"))
        assertEquals(2, feeds.holidays(2028)?.size)
        assertEquals("https://timor.tech/api/holiday/year/2028", requests.last())
        status = 503
        assertNull(feeds.weather())
        assertNull(feeds.holidays(2028))
    }
}
