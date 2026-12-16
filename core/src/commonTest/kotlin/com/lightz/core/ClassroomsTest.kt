package com.lightz.core

import com.lightz.core.classrooms.*
import kotlin.test.*

class ClassroomsTest {

    @Test
    fun roomNames_numberOf() {
        assertEquals("101", RoomNames.numberOf("北1_101", "123456789012"))
        assertEquals("101", RoomNames.numberOf("北1-101", ""))
        assertEquals("101", RoomNames.numberOf("101", ""))
        assertEquals("1", RoomNames.numberOf("北1", ""))
        assertEquals("12", RoomNames.numberOf("", "北1_12"))
    }

    @Test
    fun roomBuildingOrder_rank() {
        assertTrue(RoomBuildingOrder.rank("北1") < RoomBuildingOrder.rank("南1"))
        assertTrue(RoomBuildingOrder.rank("南5") < RoomBuildingOrder.rank("东1"))
        assertEquals(RoomBuildingOrder.rank("北1"), RoomBuildingOrder.rank(" 北1 "))
    }

    @Test
    fun roomBuildingOrder_sorted() {
        val names = listOf("东1", "南2", "北3", "南1")
        assertEquals(listOf("北3", "南1", "南2", "东1"), RoomBuildingOrder.sorted(names) { it })
    }

    @Test
    fun overlaps_adjacentNoOverlap() {
        assertFalse(RoomOccupancyGrid.overlaps(845, 855, 800, 845))
        assertFalse(RoomOccupancyGrid.overlaps(855, 940, 800, 845))
    }

    @Test
    fun overlaps_trueOverlap() {
        assertTrue(RoomOccupancyGrid.overlaps(800, 900, 800, 845))
        assertTrue(RoomOccupancyGrid.overlaps(830, 900, 800, 845))
        assertTrue(RoomOccupancyGrid.overlaps(800, 830, 800, 845))
    }

    @Test
    fun grid() {
        val units = listOf(800 to 845, 855 to 940, 1010 to 1055)
        val occ = listOf(RoomOccupation(800, 900), RoomOccupation(1010, 1100))
        assertEquals(listOf(true, true, true), RoomOccupancyGrid.grid(occ, units))
        assertEquals(listOf(true, true, false), RoomOccupancyGrid.grid(listOf(RoomOccupation(800, 900)), units))
    }

    @Test
    fun byCode_numeric() {
        assertTrue(RoomOccupancyGrid.byCode.compare("北1_101", "北1_1001") < 0)
        assertTrue(RoomOccupancyGrid.byCode.compare("北1_2", "北1_10") < 0)
    }

    @Test
    fun groupByBuilding() {
        val rooms = listOf(
            RoomRow(1, "101", 1, "北1", "科学", listOf(false)),
            RoomRow(2, "1001", 1, "北1", "科学", listOf(true)),
            RoomRow(3, "201", 2, "南2", "东风", listOf(false)),
        )
        val groups = RoomOccupancyGrid.groupByBuilding(rooms, listOf(1L, 2L))
        assertEquals(2, groups.size)
        assertEquals("北1", groups[0].first)
        assertEquals(listOf("101", "1001"), groups[0].second.map { it.code })
    }
}
