package com.lightz.core

import com.lightz.core.access.WebVpnBridge
import com.lightz.core.access.WebVpnState
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebVpnBridgeTest {
    @Test
    fun existingCasTicketLandsOnPortal() = runTest {
        val net = Scripted(
            NetworkResponse(
                302,
                "",
                mapOf("Location" to "https://webvpn.zzuli.edu.cn/homes.action", "Set-Cookie" to "wengine_vpn_ticket=synthetic"),
            ),
        )
        val result = WebVpnBridge(net).openWithCas("CASTGC=synthetic")
        assertEquals(WebVpnState.AUTHENTICATED, result.state)
        assertFalse(result.needsUser)
        assertTrue(net.lastCookie.contains("CASTGC=synthetic"))
    }

    @Test
    fun loginPageStillNeedsUser() = runTest {
        val net = Scripted(NetworkResponse(200, "<a href=\"/login?cas_login=true\">login</a>", mapOf("X-Final-Url" to "https://webvpn.zzuli.edu.cn/login?cas_login=true")))
        val result = WebVpnBridge(net).openWithCas("")
        assertEquals(WebVpnState.WAITING_USER, result.state)
        assertTrue(result.needsUser)
    }
}

private class Scripted(private val response: NetworkResponse) : NetworkClient {
    var lastCookie = ""
    override suspend fun get(url: String, headers: Map<String, String>): NetworkResponse {
        lastCookie = headers["Cookie"].orEmpty()
        return response
    }
    override suspend fun post(url: String, body: String, headers: Map<String, String>) = response
}
