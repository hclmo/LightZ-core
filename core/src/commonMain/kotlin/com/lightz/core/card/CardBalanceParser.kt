package com.lightz.core.card

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 校园卡余额响应解析。
 *
 * 移植自 ZZULIpocket 083df79 `data/ecard/EcardClient.parseCardBalance`
 * （Copyright (c) 2026 3beuml, MIT，见 THIRD_PARTY_LICENSES/ZZULIpocket-MIT.txt）。
 * 只搬可单测的解析，不发起请求，也不读取令牌。
 *
 * 响应 `data` 是数组。下标 0 常是占位卡（amount 为 0），真正余额在下标 1。
 * 取值顺序：下标 1 → 最后一个可解析金额 → 解析失败。没有 data 时不静默返回 0。
 */
object CardBalanceParser {

    class ParseException(message: String) : IllegalArgumentException(message)

    fun parse(text: String): Double {
        val root = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: throw ParseException("校园卡余额响应不是 JSON")
        val data = root["data"] as? JsonArray
            ?: throw ParseException("校园卡余额响应缺少 data 字段")
        val candidates = data.mapIndexedNotNull { index, element ->
            val amount = (element as? JsonObject)?.get("amount")?.asNumber() ?: return@mapIndexedNotNull null
            index to amount
        }
        return candidates.firstOrNull { it.first == 1 }?.second
            ?: candidates.lastOrNull()?.second
            ?: throw ParseException("校园卡余额响应里没有可解析的 amount")
    }

    private fun JsonElement.asNumber(): Double? {
        val primitive = this as? JsonPrimitive ?: return null
        return primitive.contentOrNull?.toDoubleOrNull()
    }
}
