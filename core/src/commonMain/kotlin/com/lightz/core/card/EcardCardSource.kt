package com.lightz.core.card

import com.lightz.core.ecard.EcardClient
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn

/**
 * 上游一卡通只读源的分页适配：流水走 /server/user/tradeList，余额走 balanceUrl。
 * 令牌由宿主提供；不保存密码、令牌或响应原文。只负责查询，不提供任何支付能力。
 */
class EcardPagedCardSource(
    private val ecard: EcardClient,
    private val accessToken: suspend () -> String?,
    private val userToken: suspend () -> String?,
    private val today: () -> LocalDate = { Clock.System.todayIn(TimeZone.of("Asia/Shanghai")) },
    private val pageSize: Int = 50,
) : PagedCardSource {

    override suspend fun fetchBalance(): Double {
        val token = userToken() ?: throw IllegalStateException("尚未登录统一认证")
        return ecard.fetchCardBalance(token)
    }

    override suspend fun fetchPage(days: Int, page: Int): CardPage {
        require(days > 0 && page > 0)
        val token = accessToken() ?: throw IllegalStateException("尚未获得一卡通访问令牌")
        val to = today()
        val from = to.minus(DatePeriod(days = days - 1))
        val records = ecard.fetchTradeList(
            accessToken = token,
            tradeType = "1,2,3",
            fromDate = from.toString(),
            toDate = to.toString(),
            pageNo = page - 1,
            pageSize = pageSize,
        )
        return CardPage(records, hasMore = records.size >= pageSize)
    }
}
