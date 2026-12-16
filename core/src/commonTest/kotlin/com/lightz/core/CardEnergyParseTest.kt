package com.lightz.core

import com.lightz.core.card.CardBalanceParser
import com.lightz.core.classrooms.RoomCatalogParser
import com.lightz.core.energy.EnergyQuery
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.*

/**
 * 校园卡余额、电费请求体与通用房间解析。
 * 样例全部合成，不读取旧校房间清单。
 */
class CardEnergyParseTest {

    @Test
    fun balance_prefersIndexOneOverFirstAmount() {
        val json = """
            {"code":"0","message":"成功","data":[
              {"cardNo":"0000","amount":"0"},
              {"cardNo":"1234","amount":"286.35"}
            ]}
        """.trimIndent()
        assertEquals(286.35, CardBalanceParser.parse(json), 0.001)
    }

    @Test
    fun balance_singleEntry() {
        assertEquals(12.50, CardBalanceParser.parse("""{"data":[{"amount":"12.50"}]}"""), 0.001)
    }

    @Test
    fun balance_numericAmount() {
        assertEquals(99.9, CardBalanceParser.parse("""{"data":[{"amount":0},{"amount":99.9}]}"""), 0.001)
    }

    @Test
    fun balance_fallsBackToLastAmountWhenIndexOneHasNone() {
        val json = """{"data":[{"amount":"1.00"},{"cardNo":"x"},{"amount":"55.55"}]}"""
        assertEquals(55.55, CardBalanceParser.parse(json), 0.001)
    }

    @Test
    fun balance_negative() {
        assertEquals(-3.20, CardBalanceParser.parse("""{"data":[{"amount":"0"},{"amount":"-3.20"}]}"""), 0.001)
    }

    @Test
    fun balance_missingDataThrows() {
        assertFailsWith<CardBalanceParser.ParseException> {
            CardBalanceParser.parse("""{"code":"0","message":"成功"}""")
        }
    }

    @Test
    fun balance_nonJsonThrows() {
        assertFailsWith<CardBalanceParser.ParseException> {
            CardBalanceParser.parse("<html>502 Bad Gateway</html>")
        }
    }

    @Test
    fun energyBody_encodesEveryFieldIncludingDefaults() {
        val raw = EnergyQuery.encode(
            EnergyQuery.Body(area = "99", building = "16", level = "32", room = "99-16--32-8101"),
        )
        val obj = EnergyQuery.objectOf(raw)
        assertEquals("electric", obj["utilityType"]?.jsonPrimitive?.content)
        assertEquals("", obj["bigArea"]?.jsonPrimitive?.content)
        assertEquals("99", obj["area"]?.jsonPrimitive?.content)
        assertEquals("16", obj["building"]?.jsonPrimitive?.content)
        assertEquals("", obj["unit"]?.jsonPrimitive?.content)
        assertEquals("32", obj["level"]?.jsonPrimitive?.content)
        assertEquals("99-16--32-8101", obj["room"]?.jsonPrimitive?.content)
        assertEquals("", obj["subArea"]?.jsonPrimitive?.content)
    }

    @Test
    fun energyConfig_onlyUtilityType() {
        val obj = EnergyQuery.objectOf(EnergyQuery.encodeConfig())
        assertEquals(setOf("utilityType"), obj.keys)
        assertEquals("electric", obj["utilityType"]?.jsonPrimitive?.content)
    }

    @Test
    fun locationBody_keepsEmptyAncestors() {
        val raw = EnergyQuery.encodeLocation(
            EnergyQuery.LocationQueryBody(locationType = "building", area = "106"),
        )
        val obj = EnergyQuery.objectOf(raw)
        assertEquals("electric", obj["utilityType"]?.jsonPrimitive?.content)
        assertEquals("building", obj["locationType"]?.jsonPrimitive?.content)
        assertEquals("106", obj["area"]?.jsonPrimitive?.content)
        listOf("bigArea", "building", "unit", "level", "room", "subArea").forEach { key ->
            assertEquals("", obj[key]?.jsonPrimitive?.content)
        }
    }

    @Test
    fun locationScope_fillsKnownTypesOnly() {
        val scope = EnergyQuery.LocationScope()
            .with("area", "106")
            .with("building", "3")
            .with("level", "215")
        assertEquals("106", scope.area)
        assertEquals("3", scope.building)
        assertEquals("215", scope.level)
        assertEquals("", scope.bigArea)
        assertEquals("x", scope.with("subarea", "x").subArea)
        assertEquals("y", scope.with("subArea", "y").subArea)
        assertEquals(scope, scope.with("garbage", "z"))
    }

    @Test
    fun locationResponse_parsesSyntheticAreas() {
        val raw = """
            {"success":true,"message":"成功","resultData":{"locationType":"area",
            "locationList":[{"id":"1","name":"甲校区"},{"id":"2","name":"乙校区"}],
            "nextLocationType":"building","end":false},"code":""}
        """.trimIndent()
        val level = EnergyQuery.toLevel(raw, "area")
        assertEquals("area", level.locationType)
        assertEquals("building", level.nextLocationType)
        assertFalse(level.end)
        assertEquals(listOf("甲校区", "乙校区"), level.nodes.map { it.name })
        assertEquals("2", level.nodes.first { it.name == "乙校区" }.id)
    }

    @Test
    fun locationResponse_leafRoomId() {
        val raw = """
            {"success":true,"message":"成功","resultData":{"locationType":"room",
            "locationList":[{"id":"9-3--15-305","name":"305房间"}],
            "nextLocationType":null,"end":true},"code":""}
        """.trimIndent()
        val level = EnergyQuery.toLevel(raw, "room")
        assertTrue(level.end)
        assertEquals("9-3--15-305", level.nodes.single().id)
        val parsed = EnergyQuery.parseRoomId(level.nodes.single().id)
        assertEquals("9", parsed.area)
        assertEquals("3", parsed.building)
        assertEquals("15", parsed.level)
    }

    @Test
    fun locationType_normalizesSubarea() {
        val raw = """{"success":true,"resultData":{"locationType":"subarea","locationList":[],"end":false}}"""
        assertEquals("subArea", EnergyQuery.toLevel(raw, "x").locationType)
        val empty = EnergyQuery.decodeLocation("""{"success":true,"resultData":{}}""")
        assertEquals("building", EnergyQuery.toLevel("""{"success":true,"resultData":{}}""", "building").locationType)
        assertTrue(empty.success)
    }

    @Test
    fun boundLocation_shortNameOmitsLevelAndDetectsAc() {
        val light = EnergyQuery.BoundLocation(
            area = "9",
            areaName = "甲校区",
            building = "1",
            buildingName = "测试1号楼",
            level = "31",
            levelName = "照明房间",
            room = "9-1--31-101",
            roomName = "101房间",
        )
        assertEquals("甲校区 测试1号楼 101房间", light.shortName)
        assertFalse(light.isAcMeter)
        val ac = light.copy(levelName = "空调房间", room = "9-1--32-8101")
        assertEquals("甲校区 测试1号楼 101房间", ac.shortName)
        assertTrue(ac.isAcMeter)
        assertEquals("甲校区 测试1号楼 9-1--31-101", light.copy(roomName = "").shortName)
    }

    @Test
    fun parseRoomId_splitsDoubleDash() {
        val parsed = EnergyQuery.parseRoomId("99-16--32-8101")
        assertEquals("99", parsed.area)
        assertEquals("16", parsed.building)
        assertEquals("32", parsed.level)
        assertEquals("99-16--32-8101", parsed.room)
        assertFailsWith<EnergyQuery.ParseException> { EnergyQuery.parseRoomId("bad") }
    }

    @Test
    fun roomRules_useCallerDataNotOldCampusCatalog() {
        // 「柳园」只用于验证简称规则，不代表复制了旧校楼栋或房号清单。
        val building = RoomCatalogParser.BuildingRule(
            name = "柳园20号楼",
            area = 9,
            building = 1,
            lightUnit = 31,
            acUnit = 32,
            light = listOf("101", "302"),
            ac = listOf("8101", "3021", "3022"),
        )
        assertEquals("柳20", building.shortName)
        assertEquals("柳20-101", building.shortLabel("101"))
        assertEquals("9-1--31-101", building.lightRoomId("101"))
        assertEquals("8101", building.acRoomNumberFor("101"))
        assertEquals("9-1--32-8101", building.acRoomId("101"))
        assertNull(building.copy(ac = listOf("9999")).acRoomId("101"))

        val offset = building.copy(acRule = RoomCatalogParser.AC_RULE_OFFSET, acOffset = 1000, ac = listOf("1101"))
        assertEquals(listOf("1101"), offset.acRoomNumbersFor("101"))
        val suffix = building.copy(
            acRule = RoomCatalogParser.AC_RULE_SUFFIX,
            ac = listOf("3021", "3022", "3023"),
            acPerRoom = 3,
        )
        assertEquals(listOf("3021", "3022", "3023"), suffix.acRoomNumbersFor("302"))
        assertTrue(suffix.acRuleIsExact())
        assertTrue(building.copy(acUnit = 0, acRule = RoomCatalogParser.AC_RULE_NONE).acRoomNumbersFor("101").isEmpty())

        val catalog = RoomCatalogParser.Catalog(
            listOf(RoomCatalogParser.Campus("9", "甲校区", listOf(building))),
        )
        val located = catalog.locate("9-1--32-8101")
        assertEquals("甲校区", located?.campus?.name)
        assertEquals("101", located?.room)
        assertNull(catalog.locate("abc"))
        assertNull(RoomCatalogParser.decodeRoomId(null))

        assertTrue(RoomCatalogParser.isSingleMeterRoom("106-1--15-305"))
        assertFalse(RoomCatalogParser.isSingleMeterRoom("9-1--31-101"))
        assertFalse(RoomCatalogParser.isSingleMeterRoom(null))
        assertTrue(RoomCatalogParser.byCode.compare("北1_2", "北1_10") < 0)
        assertEquals("1号宿舍楼 2层", RoomCatalogParser.BuildingRule("1号宿舍楼 2层", 1, 1).shortName)
    }
}
