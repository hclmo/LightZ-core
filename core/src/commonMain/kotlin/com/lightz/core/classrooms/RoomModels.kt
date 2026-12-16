package com.lightz.core.classrooms

data class RoomOccupation(val startTime: Int, val endTime: Int, val activityType: String = "")

data class RoomRow(
    val id: Long,
    val code: String,
    val buildingId: Long,
    val buildingName: String,
    val campusName: String,
    val occupied: List<Boolean>,
    val rawNameZh: String = "",
    val rawCode: String = "",
) {
    val freeAllDay: Boolean get() = occupied.none { it }
    val occupiedCount: Int get() = occupied.count { it }
}

object RoomNames {

    private val DIGITS = Regex("\\d+")

    fun numberOf(nameZh: String, code: String): String {
        lastDigits(nameZh)?.let { return it }
        lastDigits(code)?.let { return it }
        return nameZh.ifBlank { code }
    }

    private fun lastDigits(text: String): String? =
        DIGITS.findAll(text).lastOrNull()?.value?.takeIf { it.isNotBlank() }
}

object RoomBuildingOrder {

    private val PINNED = listOf(
        "北1", "北2", "北3", "北4", "北5",
        "南1", "南2", "南3", "南4", "南5",
    )

    fun rank(name: String): Int {
        val index = PINNED.indexOf(name.trim())
        return if (index >= 0) index else PINNED.size
    }

    fun <T> sorted(items: List<T>, nameOf: (T) -> String): List<T> =
        items.sortedBy { rank(nameOf(it)) }
}

object RoomOccupancyGrid {

    fun overlaps(occStart: Int, occEnd: Int, unitStart: Int, unitEnd: Int): Boolean =
        if (occStart < unitStart) occEnd > unitStart else occStart < unitEnd

    fun grid(
        occupations: List<RoomOccupation>,
        units: List<Pair<Int, Int>>,
    ): List<Boolean> = units.map { (start, end) ->
        occupations.any { overlaps(it.startTime, it.endTime, start, end) }
    }

    val byCode: Comparator<String> = Comparator { a, b ->
        sortKey(a).compareTo(sortKey(b))
    }

    private fun sortKey(code: String): String =
        code.replace(Regex("\\d+")) { m -> m.value.padStart(6, '0') }

    fun groupByBuilding(
        rooms: List<RoomRow>,
        buildingOrder: List<Long>,
    ): List<Pair<String, List<RoomRow>>> {
        val order = buildingOrder.withIndex().associate { (index, id) -> id to index }
        return rooms
            .groupBy { it.buildingId }
            .toList()
            .sortedBy { (buildingId, _) -> order[buildingId] ?: Int.MAX_VALUE }
            .map { (_, list) ->
                val name = list.first().buildingName
                name to list.sortedWith(compareBy(byCode) { it.code })
            }
    }
}
