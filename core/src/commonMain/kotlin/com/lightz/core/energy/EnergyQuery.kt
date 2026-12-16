package com.lightz.core.energy

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * 电费查询请求体与房间号拆分。
 *
 * 移植自 ZZULIpocket 083df79 `data/ecard/EcardClient` 的请求体组装与
 * `parseRoomId`（Copyright (c) 2026 3beuml, MIT，见
 * THIRD_PARTY_LICENSES/ZZULIpocket-MIT.txt）。
 * 只搬可单测的序列化与解析，不调用 OkHttp，不写账号。
 *
 * 上游用 kotlinx.serialization 且必须 `encodeDefaults = true`，否则带默认值的
 * `utilityType` 不会发出去，服务端返回空 templateList。这里改成显式组 JSON，
 * 不依赖序列化插件，空串和默认值同样不会被省略。
 */
object EnergyQuery {

    const val UTILITY_TYPE_ELECTRIC = "electric"

    private val json = Json { ignoreUnknownKeys = true }

    class ParseException(message: String) : IllegalArgumentException(message)

    data class ParsedRoom(
        val area: String,
        val building: String,
        val level: String,
        val room: String,
    )

    data class Body(
        val utilityType: String = UTILITY_TYPE_ELECTRIC,
        val bigArea: String = "",
        val area: String,
        val building: String,
        val unit: String = "",
        val level: String,
        val room: String,
        val subArea: String = "",
    )

    /** 读绑定房间：只带 utilityType，不带任何房间字段。 */
    data class ConfigBody(val utilityType: String = UTILITY_TYPE_ELECTRIC)

    data class LocationScope(
        val bigArea: String = "",
        val area: String = "",
        val building: String = "",
        val unit: String = "",
        val level: String = "",
        val room: String = "",
        val subArea: String = "",
    ) {
        fun with(type: String, id: String): LocationScope = when (type.lowercase()) {
            "bigarea" -> copy(bigArea = id)
            "area" -> copy(area = id)
            "building" -> copy(building = id)
            "unit" -> copy(unit = id)
            "level" -> copy(level = id)
            "room" -> copy(room = id)
            "subarea" -> copy(subArea = id)
            else -> this
        }
    }

    data class LocationQueryBody(
        val utilityType: String = UTILITY_TYPE_ELECTRIC,
        val locationType: String,
        val bigArea: String = "",
        val area: String = "",
        val building: String = "",
        val unit: String = "",
        val level: String = "",
        val room: String = "",
        val subArea: String = "",
    )

    data class LocationNode(val id: String = "", val name: String = "")

    data class LocationLevel(
        val locationType: String = "",
        val nextLocationType: String? = null,
        val end: Boolean = false,
        val nodes: List<LocationNode> = emptyList(),
    )

    data class LocationEnvelope(
        val success: Boolean = false,
        val message: String? = null,
        val resultData: LocationLevel? = null,
        val code: String? = null,
    )

    data class BoundLocation(
        val area: String = "",
        val areaName: String = "",
        val building: String = "",
        val buildingName: String = "",
        val level: String = "",
        val levelName: String = "",
        val room: String = "",
        val roomName: String = "",
    ) {
        /** 不拼 levelName：卡片上已经写了照明 / 空调。roomName 为空时退回内部房间 ID。 */
        val shortName: String
            get() = listOf(areaName, buildingName, roomName.ifBlank { room })
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { room }

        val isAcMeter: Boolean get() = levelName.contains("空调")
    }

    fun encode(body: Body): String = obj(
        "utilityType" to body.utilityType,
        "bigArea" to body.bigArea,
        "area" to body.area,
        "building" to body.building,
        "unit" to body.unit,
        "level" to body.level,
        "room" to body.room,
        "subArea" to body.subArea,
    )

    fun encodeConfig(body: ConfigBody = ConfigBody()): String = obj("utilityType" to body.utilityType)

    fun encodeLocation(body: LocationQueryBody): String = obj(
        "utilityType" to body.utilityType,
        "locationType" to body.locationType,
        "bigArea" to body.bigArea,
        "area" to body.area,
        "building" to body.building,
        "unit" to body.unit,
        "level" to body.level,
        "room" to body.room,
        "subArea" to body.subArea,
    )

    fun decodeLocation(raw: String): LocationEnvelope {
        val root = parseObject(raw) ?: throw ParseException("房间树响应不是 JSON")
        val data = root["resultData"] as? JsonObject
        return LocationEnvelope(
            success = root.bool("success") ?: false,
            message = root.string("message"),
            code = root.string("code"),
            resultData = data?.toLevel(""),
        )
    }

    /** 读取账号当前绑定房间：resultData.location 下的房间与名称；缺少 location 返回 null。 */
    fun decodeBoundLocation(raw: String): BoundLocation? {
        val root = parseObject(raw) ?: return null
        val data = root["resultData"] as? JsonObject ?: return null
        val loc = data["location"] as? JsonObject ?: return null
        val room = loc.string("room").orEmpty()
        if (room.isBlank()) return null
        return BoundLocation(
            area = loc.string("area").orEmpty(),
            areaName = loc.string("areaName").orEmpty(),
            building = loc.string("building").orEmpty(),
            buildingName = loc.string("buildingName").orEmpty(),
            level = loc.string("level").orEmpty(),
            levelName = loc.string("levelName").orEmpty(),
            room = room,
            roomName = loc.string("roomName").orEmpty(),
        )
    }

    /** locationType 缺失时退回调用方问的那一层；`subarea` 统一成 `subArea`。 */
    fun toLevel(raw: String, fallbackType: String): LocationLevel {
        val data = parseObject(raw)?.get("resultData") as? JsonObject
            ?: throw ParseException("房间树响应缺少 resultData")
        return data.toLevel(fallbackType)
    }

    fun objectOf(raw: String): JsonObject = json.parseToJsonElement(raw).jsonObject

    /** `99-16--32-8101` → area=99, building=16, level=32, room 保持原样。 */
    fun parseRoomId(roomId: String): ParsedRoom {
        val parts = roomId.split("--")
        if (parts.size != 2) {
            throw ParseException("房间号格式不正确（应为 area-building--level-room）")
        }
        val left = parts[0].split("-")
        val right = parts[1].split("-")
        if (left.size != 2 || right.size != 2 || (left + right).any { it.isBlank() }) {
            throw ParseException("房间号格式不正确")
        }
        return ParsedRoom(area = left[0], building = left[1], level = right[0], room = roomId)
    }

    private fun JsonObject.toLevel(fallbackType: String): LocationLevel {
        val type = string("locationType").orEmpty().ifBlank { fallbackType }
        val next = string("nextLocationType")?.takeIf { it.isNotBlank() }
        val nodes = (this["locationList"] as? JsonArray).orEmpty().mapNotNull { element ->
            val node = element as? JsonObject ?: return@mapNotNull null
            LocationNode(id = node.string("id").orEmpty(), name = node.string("name").orEmpty())
        }
        return LocationLevel(
            locationType = if (type.equals("subarea", ignoreCase = true)) "subArea" else type,
            nextLocationType = next,
            end = bool("end") ?: false,
            nodes = nodes,
        )
    }

    private fun obj(vararg fields: Pair<String, String>): String =
        buildString {
            append('{')
            fields.forEachIndexed { index, (key, value) ->
                if (index > 0) append(',')
                append('"').append(escape(key)).append("\":\"")
                append(escape(value)).append('"')
            }
            append('}')
        }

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

    private fun parseObject(raw: String): JsonObject? = try {
        json.parseToJsonElement(raw) as? JsonObject
    } catch (_: Exception) {
        null
    }

    private fun JsonObject.string(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (!primitive.isString && primitive.booleanOrNull != null) return null
        return primitive.contentOrNull
    }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
}
