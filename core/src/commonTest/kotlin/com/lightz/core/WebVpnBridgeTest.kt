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

    @Test
    fun portalLinkGivesAcademicWebVpnPrefix() = runTest {
        val portal = """<html><a href="/https/vpntoken123/student/index.jsp">本科教务管理系统</a></html>"""
        val net = Scripted(NetworkResponse(200, portal, mapOf("X-Final-Url" to "https://webvpn.zzuli.edu.cn/homes.action")))
        val bridge = WebVpnBridge(net)
        val result = bridge.openWithCas("CASTGC=synthetic")
        assertEquals(WebVpnState.AUTHENTICATED, result.state)
        assertEquals("/https/vpntoken123", bridge.academicPrefix())
    }

    @Test
    fun portalWithoutAcademicLinkDoesNotGuessPrefix() = runTest {
        val portal = """<html><a href="/https/vpntoken123/other/index.jsp">图书馆</a></html>"""
        val net = Scripted(NetworkResponse(200, portal, mapOf("X-Final-Url" to "https://webvpn.zzuli.edu.cn/homes.action")))
        val bridge = WebVpnBridge(net)
        bridge.openWithCas("CASTGC=synthetic")
        assertEquals(null, bridge.academicPrefix())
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
