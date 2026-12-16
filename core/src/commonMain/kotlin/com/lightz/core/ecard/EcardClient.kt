package com.lightz.core.ecard

import com.lightz.core.card.CardBalanceParser
import com.lightz.core.card.CardTransaction
import com.lightz.core.energy.EnergyQuery
import com.lightz.core.storage.NetworkClient
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 一卡通只读客户端（上游 ZZULIpocket `data/ecard/EcardClient` 的 KMP 适配）。
 *
 * 只包含查询：CAS 令牌换一卡通 accessToken、校园卡余额/流水/交易类型、电费分表读数、
 * 绑定房间与房间树。没有任何扣款、充值或下单方法。基础地址由宿主注入，
 * 不把旧校域名硬编码为轻大在线来源。
 */
class EcardClient(
    private val network: NetworkClient,
    private val baseUrl: String,
    private val balanceUrl: String,
) {
    data class Tokens(val accessToken: String, val refreshToken: String = "")
    data class TradeType(val type: String, val name: String)

    class ParseException(message: String) : IllegalArgumentException(message)
    class RequestException(message: String) : IllegalStateException(message)

    private val json = Json { ignoreUnknownKeys = true }

    /** GET /server/auth/host/open?host=11&org=2&token=...，从 302 Location 取 tid。 */
    suspend fun fetchTid(userToken: String): String {
        val url = "$baseUrl/server/auth/host/open?host=11&org=2&token=${encode(userToken)}"
        val response = network.get(url, mapOf("User-Agent" to UA))
        val location = response.headers.entries.firstOrNull { it.key.equals("Location", true) }?.value
            ?: throw RequestException("一卡通登录未返回重定向")
        val tid = Regex("[?&]tid=([^&#\\s]+)").find(location)?.groupValues?.get(1)
            ?: throw ParseException("一卡通重定向里没有 tid")
        return decode(tid)
    }

    suspend fun exchangeTokens(userToken: String): Tokens {
        val tid = fetchTid(userToken)
        val response = network.post(
            "$baseUrl/server/auth/getToken",
            """{"tid":"${escape(tid)}"}""",
            mapOf("Content-Type" to "application/json", "User-Agent" to UA),
        )
        if (response.status !in 200..299) throw RequestException("一卡通令牌交换失败（HTTP ${response.status}）")
        val result = parseObject(response.body)?.get("resultData") as? JsonObject
            ?: throw ParseException("一卡通令牌响应缺少 resultData")
        val access = result.str("accessToken")?.takeIf { it.isNotBlank() }
            ?: throw ParseException("一卡通令牌响应缺少 accessToken")
        return Tokens(access, result.str("refreshToken").orEmpty())
    }

    /** 校园卡余额；令牌只放请求头。 */
    suspend fun fetchCardBalance(userToken: String): Double {
        val response = network.get(balanceUrl, mapOf("X-Id-Token" to userToken, "User-Agent" to UA))
        if (response.status !in 200..299) throw RequestException("校园卡余额查询失败（HTTP ${response.status}）")
        return try {
            CardBalanceParser.parse(response.body)
        } catch (error: CardBalanceParser.ParseException) {
            throw ParseException(error.message ?: "校园卡余额无法解析")
        }
    }

    suspend fun fetchTradeTypes(accessToken: String): List<TradeType> {
        val response = network.post(
            "$baseUrl/server/user/tradeListType",
            "{}",
            authHeaders(accessToken),
        )
        if (response.status !in 200..299) throw RequestException("交易类型查询失败（HTTP ${response.status}）")
        val list = parseObject(response.body)?.get("resultData") as? JsonArray
            ?: throw ParseException("交易类型响应缺少 resultData")
        return list.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val type = obj.str("type").orEmpty()
            val name = obj.str("name").orEmpty()
            if (type.isBlank()) null else TradeType(type, name)
        }
    }

    /** 流水分页查询；pageNo 从 0 开始，returns 页内记录（不另做去重，交给仓储）。 */
    suspend fun fetchTradeList(
        accessToken: String,
        tradeType: String = "1,2,3",
        fromDate: String,
        toDate: String,
        pageNo: Int = 0,
        pageSize: Int = 50,
    ): List<CardTransaction> {
        require(tradeType.isNotBlank() && pageNo >= 0 && pageSize > 0)
        val body = """{"pageSize":"$pageSize","pageNo":$pageNo,"tradeType":"${escape(tradeType)}","fromDate":"${escape(fromDate)}","toDate":"${escape(toDate)}"}"""
        val response = network.post("$baseUrl/server/user/tradeList", body, authHeaders(accessToken))
        if (response.status !in 200..299) throw RequestException("校园卡流水查询失败（HTTP ${response.status}）")
        val list = parseObject(response.body)?.get("resultData") as? JsonArray
            ?: throw ParseException("校园卡流水响应缺少 resultData")
        val zone = TimeZone.of("Asia/Shanghai")
        return list.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val journo = obj.str("journo").orEmpty()
            if (journo.isBlank()) return@mapNotNull null
            val amount = obj.str("amt")?.toDoubleOrNull() ?: return@mapNotNull null
            val date = obj.str("date").orEmpty()
            val ts = runCatching {
                kotlinx.datetime.LocalDateTime.parse(date.replace(' ', 'T')).toInstant(zone).toEpochMilliseconds()
            }.getOrDefault(0L)
            val refund = obj.str("isRefund").let { it == "1" || it.equals("true", ignoreCase = true) }
            CardTransaction(
                journo = journo,
                summary = obj.str("summary").orEmpty(),
                merchantName = obj.str("merchantName").orEmpty(),
                dateText = date,
                ts = ts,
                amount = amount,
                isRefund = refund,
                tradeType = if (amount < 0) "1" else "2",
            )
        }
    }

    /** 电费余额（照明/空调按房间号区分，走 /server/utilities/account）。 */
    suspend fun fetchEnergyQuantity(accessToken: String, roomId: String): Double {
        val parsed = try {
            EnergyQuery.parseRoomId(roomId)
        } catch (error: EnergyQuery.ParseException) {
            throw ParseException(error.message ?: "房间号格式不正确")
        }
        val body = EnergyQuery.encode(
            EnergyQuery.Body(
                area = parsed.area,
                building = parsed.building,
                level = parsed.level,
                room = parsed.room,
            )
        )
        val response = network.post("$baseUrl/server/utilities/account", body, authHeaders(accessToken))
        if (response.status !in 200..299) throw RequestException("电费查询失败（HTTP ${response.status}）")
        val root = parseObject(response.body) ?: throw ParseException("电费响应不是 JSON")
        val templates = ((root["resultData"] as? JsonObject)?.get("templateList") as? JsonArray)
            ?: throw ParseException("电费响应缺少 templateList")
        val value = templates.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            if (obj.str("code") != "quantity") null else obj["value"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        }.firstOrNull()
        return value ?: throw ParseException("电费响应缺少 quantity 数值")
    }

    suspend fun fetchBoundLocation(accessToken: String): EnergyQuery.BoundLocation {
        val response = network.post(
            "$baseUrl/server/utilities/config",
            EnergyQuery.encodeConfig(),
            authHeaders(accessToken),
        )
        if (response.status !in 200..299) throw RequestException("绑定房间查询失败（HTTP ${response.status}）")
        return EnergyQuery.decodeBoundLocation(response.body) ?: throw ParseException("绑定房间响应缺少 location")
    }

    suspend fun fetchLocationLevel(
        accessToken: String,
        locationType: String,
        scope: EnergyQuery.LocationScope = EnergyQuery.LocationScope(),
        nextLocationType: String? = null,
    ): EnergyQuery.LocationLevel {
        val type = nextLocationType ?: locationType
        val body = EnergyQuery.encodeLocation(
            EnergyQuery.LocationQueryBody(
                locationType = type,
                bigArea = scope.bigArea,
                area = scope.area,
                building = scope.building,
                unit = scope.unit,
                level = scope.level,
                room = scope.room,
                subArea = scope.subArea,
            )
        )
        val response = network.post("$baseUrl/server/utilities/location", body, authHeaders(accessToken))
        if (response.status !in 200..299) throw RequestException("房间树查询失败（HTTP ${response.status}）")
        val envelope = try {
            EnergyQuery.decodeLocation(response.body)
        } catch (error: EnergyQuery.ParseException) {
            throw ParseException(error.message ?: "房间树响应无法解析")
        }
        if (!envelope.success) throw ParseException(envelope.message ?: "房间树查询失败")
        return envelope.resultData ?: throw ParseException("房间树响应缺少 resultData")
    }

    private fun authHeaders(token: String): Map<String, String> = mapOf(
        "Authorization" to token,
        "Content-Type" to "application/json",
        "User-Agent" to UA,
    )

    private fun parseObject(raw: String): JsonObject? = try {
        json.parseToJsonElement(raw) as? JsonObject
    } catch (_: Exception) {
        null
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun escape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun encode(value: String): String = buildString {
        value.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and 0xFF
            val ch = code.toChar()
            if (ch.isLetterOrDigit() || ch in "-_.~") append(ch) else append("%${code.toString(16).uppercase().padStart(2, '0')}")
        }
    }

    private fun decode(value: String): String =
        Regex("%([0-9A-Fa-f]{2})").replace(value) { match ->
            match.groupValues[1].toInt(16).toChar().toString()
        }

    private companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 14) LightZCore"
    }
}
