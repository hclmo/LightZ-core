package com.lightz.core.gms

import kotlinx.serialization.Serializable

/**
 * 研究生教务课表的纯数据模型。
 *
 * 移植自 ZZULIpocket 083df79 `GmsClient` 的 DTO / Session / WeekEntry 与
 * `GmsScheduleSource.GradLesson`（MIT，Copyright (c) 2026 3beuml）。
 * 只保留解析与展开需要的字段，不含网络客户端。
 */

@Serializable
data class GmsTerm(
    val value: String = "",
    val text: String = "",
    val selected: Boolean = false,
)

@Serializable
data class GmsTermList(
    val termcode: List<GmsTerm> = emptyList(),
)

@Serializable
data class GmsRow(
    val id: String? = null,
    val jcid: String = "",
    val mc: String = "",
    val sjbz: String? = null,
    val z1: String? = null,
    val z2: String? = null,
    val z3: String? = null,
    val z4: String? = null,
    val z5: String? = null,
    val z6: String? = null,
    val z7: String? = null,
    val xq: String? = null,
    val jsxm: String? = null,
    val xkfs: String? = null,
)

@Serializable
data class GmsTermTable(
    val rows: List<GmsRow> = emptyList(),
)

/** 一格解析后的一节课，周次仍是区间。 */
data class GmsLesson(
    val period: Int,
    val periodName: String,
    val weekday: Int,
    val weeks: List<IntRange>?,
    val courseName: String,
    val courseCode: String? = null,
    val className: String? = null,
    val teacher: String?,
    val room: String?,
    val selective: Boolean = false,
)

/** 展开到具体教学周后的一格。 */
data class GmsWeekEntry(
    val weekIndex: Int,
    val weekday: Int,
    val period: Int,
    val courseName: String,
    val courseCode: String?,
    val className: String?,
    val teacher: String?,
    val room: String?,
)

/** 本周课表用来对齐教学周的扁平课。 */
data class GmsGradLesson(
    val weekday: Int,
    val period: Int,
    val courseName: String,
)
