package com.lightz.core.classrooms

/**
 * 宿舍房间 ID 的通用解析、空调号推导与排序。
 *
 * 移植自 ZZULIpocket 083df79 `data/room/RoomCatalog.kt` 的纯函数
 * （Copyright (c) 2026 3beuml, MIT，见 THIRD_PARTY_LICENSES/ZZULIpocket-MIT.txt）。
 *
 * 未复制旧校房间清单：上游 `assets/rooms.json` 与测试里的郑州大学校区、
 * 楼栋、房号列表属于旧校数据，不进入本仓库。这里只保留调用方传入楼栋规则后
 * 就能单测的解析、简称和排序。
 */
object RoomCatalogParser {

    const val AC_RULE_PREFIX8 = "prefix8"
    const val AC_RULE_OFFSET = "offset"
    const val AC_RULE_SUFFIX = "suffix"
    const val AC_RULE_NONE = "none"

    /** 上游确认整间只有一个电表的区域码。判定只看区域，不看资产里有几路表。 */
    const val SINGLE_METER_AREA = "106"

    data class RoomIdParts(val area: Int, val building: Int, val unit: Int, val room: String) {
        val id: String get() = "$area-$building--$unit-$room"
    }

    data class BuildingRule(
        val name: String,
        val area: Int,
        val building: Int,
        val lightUnit: Int = 0,
        val acUnit: Int = 0,
        val light: List<String> = emptyList(),
        val ac: List<String> = emptyList(),
        val acRule: String = AC_RULE_PREFIX8,
        val acOffset: Int = 0,
        val acPerRoom: Int = 1,
        val acOverride: Map<String, List<String>> = emptyMap(),
    ) {
        val roomNumbers: List<String> get() = if (light.isNotEmpty()) light else ac

        /**
         * 只给「柳/荷/菊/松 + 园 + 数字」缩短。其他名字保持原样，
         * 避免「北区1号楼」缩成「北1」、「1号宿舍楼 2层」缩成「12」。
         */
        val shortName: String
            get() {
                val match = GARDEN.find(name) ?: return name
                return match.groupValues[1].take(1) + match.groupValues[2]
            }

        fun shortLabel(room: String): String = "$shortName-$room"

        fun lightRoomId(room: String): String? =
            if (lightUnit > 0) "$area-$building--$lightUnit-$room" else null

        fun acRoomNumbersFor(room: String): List<String> {
            if (acUnit <= 0) return emptyList()
            acOverride[room]?.let { return it }
            return when (acRule) {
                AC_RULE_PREFIX8 -> listOf("8$room").filter { it in acIndex }
                AC_RULE_OFFSET -> room.toIntOrNull()
                    ?.plus(acOffset)
                    ?.toString()
                    ?.let { listOf(it) }
                    ?.filter { it in acIndex }
                    .orEmpty()
                AC_RULE_SUFFIX -> (1..4).map { room + it }.filter { it in acIndex }
                else -> emptyList()
            }
        }

        fun acRoomNumberFor(room: String): String? = acRoomNumbersFor(room).firstOrNull()

        fun acRuleIsExact(): Boolean = acRule != AC_RULE_NONE

        fun acRoomIds(room: String): List<String> {
            if (acUnit <= 0) return emptyList()
            return acRoomNumbersFor(room).map { "$area-$building--$acUnit-$it" }
        }

        fun acRoomId(room: String): String? = acRoomIds(room).firstOrNull()

        private val acIndex: Set<String> get() = ac.toSet()
    }

    data class Campus(val code: String, val name: String, val buildings: List<BuildingRule> = emptyList())

    data class Catalog(val campuses: List<Campus> = emptyList()) {
        val buildings: List<BuildingRule> get() = campuses.flatMap { it.buildings }

        fun locate(roomId: String?): LocatedRoom? {
            val parts = decodeRoomId(roomId) ?: return null
            for (campus in campuses) {
                val building = campus.buildings.firstOrNull {
                    it.area == parts.area && it.building == parts.building
                } ?: continue
                val room = when {
                    building.lightUnit > 0 && parts.unit == building.lightUnit -> parts.room
                    building.acUnit > 0 && parts.unit == building.acUnit ->
                        parts.room.removePrefix("8").takeIf { it in building.light } ?: parts.room
                    else -> continue
                }
                return LocatedRoom(campus, building, room)
            }
            return null
        }
    }

    data class LocatedRoom(val campus: Campus, val building: BuildingRule, val room: String)

    private val GARDEN = Regex("""^([柳荷菊松]园)(\d+)""")
    private val ROOM_ID = Regex("""^(\d+)-(\d+)--(\d+)-(.+)$""")

    fun decodeRoomId(raw: String?): RoomIdParts? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val match = ROOM_ID.find(text) ?: return null
        return RoomIdParts(
            area = match.groupValues[1].toIntOrNull() ?: return null,
            building = match.groupValues[2].toIntOrNull() ?: return null,
            unit = match.groupValues[3].toIntOrNull() ?: return null,
            room = match.groupValues[4],
        )
    }

    fun isSingleMeterRoom(roomId: String?): Boolean =
        decodeRoomId(roomId)?.area?.toString() == SINGLE_METER_AREA

    /** 数字段左补零，避免 `2` 排在 `10` 后面。 */
    fun sortKey(code: String): String = code.replace(Regex("\\d+")) { it.value.padStart(6, '0') }

    val byCode: Comparator<String> = Comparator { left, right -> sortKey(left).compareTo(sortKey(right)) }
}
