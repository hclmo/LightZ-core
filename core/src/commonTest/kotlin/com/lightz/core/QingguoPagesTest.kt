package com.lightz.core

import com.lightz.core.qingguo.QingguoPages
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class QingguoPagesTest {
    @Test
    fun gradesProfileAndRoomsFromSyntheticHtml() = runTest {
        val pages = QingguoPages(PageNet()) { "JSESSIONID=synthetic" }
        assertEquals("合成课", pages.grades(2025).single().course)
        assertEquals("示意", pages.profile().name)
        assertEquals("A101", pages.freeRooms(emptyMap()).single().name)
    }
}

private class PageNet : NetworkClient {
    override suspend fun get(url: String, headers: Map<String, String>): NetworkResponse =
        NetworkResponse(200, """<table><tr><td>学号</td><td>540000000000</td></tr><tr><td>姓名</td><td>示意</td></tr></table>""")

    override suspend fun post(url: String, body: String, headers: Map<String, String>): NetworkResponse {
        val html = if (url.contains("kxjs") || url.contains("dykb")) {
            """<table><tr><td>A101</td><td>40</td></tr></table>"""
        } else {
            """<table><tr><td>课程</td><td>学分</td><td>综合</td></tr><tr><td>合成课</td><td>2</td><td>90</td></tr></table>"""
        }
        return NetworkResponse(200, html)
    }
}
