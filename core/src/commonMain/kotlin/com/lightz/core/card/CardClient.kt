package com.lightz.core.card

import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.NetworkClient

/**
 * 校园卡只读查询。主机用学校档案，不沿用郑州大学 ecard 域名。
 * 令牌只放请求头，错误信息不回传响应正文。
 */
class CardClient(private val network: NetworkClient, private val baseUrl: String = SchoolProfile.CAMPUS_CARD_BASE) {
    suspend fun balance(accessToken: String): Double {
        val response = network.post(
            "$baseUrl/server/user/cardBalance",
            "{}",
            mapOf("Authorization" to "Bearer $accessToken", "Content-Type" to "application/json"),
        )
        if (response.status !in 200..299) throw CardBalanceParser.ParseException("校园卡余额请求失败")
        return CardBalanceParser.parse(response.body)
    }
}
