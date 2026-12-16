package com.lightz.core

import com.lightz.core.access.KysQrLogin
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KysQrLoginTest {
    @Test
    fun pollThenCompleteAdoptsJwglSession() = runTest {
        val net = QrNet()
        val login = KysQrLogin(net) { "0123456789abcdef" }
        val uuid = login.start()
        assertTrue(login.qrContent(uuid).contains("openAuth?uuid=0123456789abcdef"))
        val poll = login.poll(uuid, "")
        assertEquals("alreadyAuthorized", poll.code)
        assertTrue(login.complete())
        assertTrue(login.jwglCookie().contains("JSESSIONID=synthetic"))
    }
}

private class QrNet : NetworkClient {
    override suspend fun get(url: String, headers: Map<String, String>): NetworkResponse {
        val cookie = if (url.contains("cas/login")) "JSESSIONID=synthetic" else "TGC=synthetic"
        return NetworkResponse(200, "ok", mapOf("Set-Cookie" to cookie))
    }
    override suspend fun post(url: String, body: String, headers: Map<String, String>): NetworkResponse =
        NetworkResponse(200, """{"obj":{"code":"alreadyAuthorized","token":"next"}}""")
}
