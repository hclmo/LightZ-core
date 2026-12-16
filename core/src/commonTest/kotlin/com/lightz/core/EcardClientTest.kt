package com.lightz.core

import com.lightz.core.card.EcardPagedCardSource
import com.lightz.core.ecard.EcardClient
import com.lightz.core.energy.EcardEnergySource
import com.lightz.core.energy.EnergyBinding
import com.lightz.core.energy.EnergyMeter
import com.lightz.core.energy.EnergyQuery
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EcardClientTest {
    @Test
    fun tokenExchangeUsesRedirectLocationAndPostTid() = runTest {
        val net = EcardScripted { req ->
            when {
                req.first.endsWith("/server/auth/host/open?host=11&org=2&token=cas%2Btoken") ->
                    NetworkResponse(302, "", mapOf("Location" to "/cas/callback?tid=abc%2B123"))
                req.first.endsWith("/server/auth/getToken") -> {
                    assertTrue(req.second.contains("\"tid\":\"abc+123\""))
                    NetworkResponse(200, """{"success":true,"resultData":{"accessToken":"access-1","refreshToken":"r"}}""")
                }
                else -> error("unexpected ${req.first}")
            }
        }
        val client = EcardClient(net, "https://ecard.example.edu", "https://card.example.edu/balance")
        val tokens = client.exchangeTokens("cas+token")
        assertEquals("access-1", tokens.accessToken)
        assertEquals("r", tokens.refreshToken)
    }

    @Test
    fun tradeListParsesSignedAmountsAndPointsToBalanceReadOnly() = runTest {
        val net = EcardScripted { req ->
            when {
                req.first.endsWith("/server/user/tradeList") -> {
                    assertTrue(req.third.contains("\"pageNo\":0"))
                    assertTrue(req.third.contains("\"tradeType\":\"1,2,3\""))
                    NetworkResponse(
                        200,
                        """{"success":true,"resultData":[
                            {"summary":"食堂","merchantName":"一食堂","date":"2026-12-16 12:30:00","amt":"-12.50","isRefund":"0","journo":"J1"},
                            {"summary":"充值","merchantName":"完美校园","date":"2026-12-15 08:00:00","amt":"100.00","isRefund":"0","journo":"J2"}
                        ]}""",
                    )
                }
                req.first.endsWith("/balance") -> NetworkResponse(200, """{"data":[{"amount":0},{"amount":88.5}]}""")
                else -> error("unexpected ${req.first}")
            }
        }
        val client = EcardClient(net, "https://ecard.example.edu", "https://card.example.edu/balance")
        val source = EcardPagedCardSource(
            client,
            accessToken = { "access-1" },
            userToken = { "cas-1" },
            today = { LocalDate(2026, 12, 17) },
            pageSize = 50,
        )
        val page = source.fetchPage(7, 1)
        assertEquals(2, page.transactions.size)
        assertEquals(-12.5, page.transactions[0].amount)
        assertEquals(100.0, page.transactions[1].amount)
        assertEquals(false, page.hasMore)
        assertEquals(88.5, source.fetchBalance())
    }

    @Test
    fun energyReadsQuantityAndBoundLocationWithoutWriting() = runTest {
        val net = EcardScripted { req ->
            when {
                req.first.endsWith("/server/utilities/account") -> {
                    assertTrue(req.third.contains("\"utilityType\":\"electric\""))
                    assertTrue(req.third.contains("\"room\":\"99-16--32-8101\""))
                    NetworkResponse(200, """{"success":true,"resultData":{"templateList":[{"code":"quantity","value":23.5}]}}""")
                }
                req.first.endsWith("/server/utilities/config") -> NetworkResponse(
                    200,
                    """{"success":true,"resultData":{"location":{"area":"99","areaName":"东风校区","building":"16","buildingName":"北1","level":"32","levelName":"照明","room":"99-16--32-8101","roomName":"101"}}}""",
                )
                req.first.endsWith("/server/utilities/location") -> NetworkResponse(
                    200,
                    """{"success":true,"resultData":{"locationType":"area","nextLocationType":"building","end":false,"locationList":[{"id":"1","name":"东风校区"}]}}""",
                )
                else -> error("unexpected ${req.first}")
            }
        }
        val client = EcardClient(net, "https://ecard.example.edu", "https://card.example.edu/balance")
        val source = EcardEnergySource(client, accessToken = { "access-1" })
        assertEquals(23.5, source.readKwh(EnergyBinding("99-16--32-8101", EnergyMeter.LIGHT)))
        assertEquals(23.5, source.readKwh(EnergyBinding("99-16--32-8101", EnergyMeter.AC)))

        val bound = client.fetchBoundLocation("access-1")
        assertEquals("99-16--32-8101", bound.room)
        assertEquals(false, bound.isAcMeter)
        val level = client.fetchLocationLevel("access-1", "area")
        assertEquals("东风校区", level.nodes.single().name)
        assertEquals("building", level.nextLocationType)
        val parsed = EnergyQuery.parseRoomId("99-16--32-8101")
        assertEquals("99", parsed.area)
    }

    private class EcardScripted(private val handler: (Triple<String, String, String>) -> NetworkResponse) : NetworkClient {
        override suspend fun get(url: String, headers: Map<String, String>) = handler(Triple(url, "", ""))
        override suspend fun post(url: String, body: String, headers: Map<String, String>) = handler(Triple(url, body, body))
    }
}
