package com.lightz.core

import com.lightz.core.card.CardClient
import com.lightz.core.energy.CloudPaymentClient
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OnlineClientsTest {
    @Test
    fun paymentAndCardUseInjectedResponses() = runTest {
        val net = object : NetworkClient {
            override suspend fun get(url: String, headers: Map<String, String>): NetworkResponse {
                assertTrue(url.contains("schoolcode=10462"))
                return NetworkResponse(200, """{"returncode":"100","quantity":"12.5","quantityunit":"度","description":"示意宿舍"}""")
            }
            override suspend fun post(url: String, body: String, headers: Map<String, String>): NetworkResponse =
                NetworkResponse(200, """{"data":[{"amount":0},{"amount":18.2}]}""")
        }
        assertEquals("12.5", CloudPaymentClient(net).query("cookie=synthetic", "room").quantity)
        assertEquals(18.2, CardClient(net, "https://card.example.edu").balance("synthetic-token"))
        assertEquals("abc", CloudPaymentClient.roomVerifyFromUrl("https://example.edu/pay?roomverify=abc&x=1"))
    }
}
