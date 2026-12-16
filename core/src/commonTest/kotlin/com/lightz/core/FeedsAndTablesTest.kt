package com.lightz.core

import com.lightz.core.overview.HolidayFeed
import com.lightz.core.overview.WeatherFeed
import com.lightz.core.qingguo.HtmlTables
import com.lightz.core.qingguo.FreeRoomTable
import com.lightz.core.reports.ReportParser
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedsAndTablesTest {
    @Test
    fun holidayAndWeatherParseSyntheticJson() {
        val holidays = HolidayFeed.parse("""{"holiday":{"10-01":{"holiday":true,"name":"国庆节"}}}""", 2026)
        assertEquals("国庆节", holidays.single().name)
        val weather = WeatherFeed.parse("""{"current":{"temperature_2m":21.4,"weather_code":0},"daily":{"temperature_2m_max":[28],"temperature_2m_min":[16]}}""")
        assertEquals("21°", weather?.currentTemp)
        assertEquals("晴", weather?.text)
    }

    @Test
    fun gradeTableBecomesItems() {
        val html = """<table><tr><td>课程</td><td>学分</td><td>平时</td><td>综合</td></tr>
            <tr><td>合成课</td><td>2</td><td>90</td><td>88</td></tr></table>"""
        val items = ReportParser.grades(HtmlTables.rows(html))
        assertEquals("合成课", items.single().course)
        assertEquals("88", items.single().total)
        val rooms = FreeRoomTable.parse(HtmlTables.rows("""<table><tr><td>A101</td><td>40</td></tr></table>"""))
        assertEquals("40", rooms.single().capacity)
    }
}
