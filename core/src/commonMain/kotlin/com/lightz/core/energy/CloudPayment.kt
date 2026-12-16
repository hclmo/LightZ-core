package com.lightz.core.energy

import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.NetworkClient

/**
 * 宿舍购电余额查询。
 *
 * 路径对齐 ZZULIpocket CloudPaymentClient：schoolcode 用轻工大档案，不硬编码旧校。
 * Cookie 由宿主注入，不写入日志。
 */
class CloudPaymentClient(private val network: NetworkClient) {
    data class RoomState(val quantity: String, val unit: String, val room: String)

    suspend fun query(cookie: String, roomVerify: String): RoomState {
        val url = "$BASE/CloudPayment/user/getRoomState.do" +
            "?payProId=3161&schoolcode=${SchoolProfile.PERFECT_CAMPUS_SCHOOL_CODE}&businesstype=2&roomverify=$roomVerify"
        val response = network.get(
            url,
            mapOf(
                "Accept" to "application/json",
                "X-Requested-With" to "XMLHttpRequest",
                "Referer" to "$BASE/CloudPayment/bill/selectPayProject.do?payProId=3161&schoolcode=${SchoolProfile.PERFECT_CAMPUS_SCHOOL_CODE}&businesstype=2",
                "Cookie" to cookie.trim(),
                "User-Agent" to "Mozilla/5.0 (Linux; Android 14) LightZCore",
            ),
        )
        if (response.status !in 200..299 || !response.body.trimStart().startsWith("{")) {
            throw IllegalStateException("电费查询失败")
        }
        val code = Regex(""""returncode"\s*:\s*"([^"]+)"""").find(response.body)?.groupValues?.get(1)
        if (code != "100") throw IllegalStateException("电费查询未成功")
        fun field(name: String) = Regex(""""$name"\s*:\s*"([^"]*)"""").find(response.body)?.groupValues?.get(1).orEmpty()
        return RoomState(field("quantity"), field("quantityunit").ifBlank { "度" }, field("description"))
    }

    companion object {
        private const val BASE = "https://h5cloud.17wanxiao.com:18443"
        fun roomVerifyFromUrl(url: String): String? =
            Regex("""[?&]roomverify=([^&]+)""").find(url)?.groupValues?.get(1)
    }
}
