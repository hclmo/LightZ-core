package com.lightz.core.qingguo

/**
 * 青果课表 HTML 解析。
 *
 * 行为对齐 ZZULIpocket 083df79 `QingguoTimetableParser`（MIT）。
 * commonMain 不依赖 jsoup：用标签扫描取出课程格，字段规则与上游一致。
 */
data class QingguoCourse(
    val name: String,
    val teacher: String?,
    val room: String?,
    val weeks: List<Int>,
    val weekday: Int,
    val startUnit: Int,
    val endUnit: Int,
)

object QingguoTimetableParser {

    fun parse(html: String): List<QingguoCourse> = parse(html, strict = false).orEmpty()

    internal fun parseConfirmed(html: String): List<QingguoCourse>? =
        parse(html, strict = true)?.takeIf { it.isNotEmpty() }

    private fun parse(html: String, strict: Boolean): List<QingguoCourse>? {
        if (html.isBlank()) return emptyList()
        val table = selectTable(html, allowFallback = !strict) ?: return null
        val out = ArrayList<QingguoCourse>()
        val rows = splitTags(table, "tr")
        var unitByRow = 0
        rows.forEachIndexed { rowIndex, tr ->
            val cells = splitTags(tr, "td")
            if (cells.isEmpty()) return@forEachIndexed
            val unitCell = cells.firstOrNull { classNames(it).contains("td1") }
            val rowUnit = unitCell?.let { textOf(it) }?.let { text ->
                Regex("(\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull()
            }
            if (rowUnit != null) unitByRow = rowUnit else if (rowIndex > 0) unitByRow += 1
            val courseCells = if (unitCell != null) {
                cells.filterNot { classNames(it).contains("td1") }
            } else {
                cells.drop(1)
            }
            if (courseCells.isEmpty()) return@forEachIndexed
            courseCells.take(7).forEachIndexed { index, cell ->
                val weekday = index + 1
                val entries = courseDivs(cell)
                if (strict && classNames(cell).contains("td") && entries.isEmpty() && textOf(cell).isNotBlank()) return null
                if (strict && entries.isNotEmpty() && (courseCells.size > 7 ||
                        attr(cell, "colspan")?.let { it != "1" } == true)) return null
                entries.forEach { div ->
                    val course = parseCourse(div, weekday, unitByRow, strict)
                    if (course != null) out += course else if (strict) return null
                }
            }
        }
        return out.distinct()
    }

    internal fun parseWeeks(raw: String?): List<Int> {
        val text = raw.orEmpty()
            .replace("单", "")
            .replace("双", "")
            .replace("周", "")
            .replace(" ", "")
            .trim()
        if (text.isEmpty()) return emptyList()
        val out = sortedSetOf<Int>()
        text.split(',').forEach { part ->
            val piece = part.trim()
            if (piece.isEmpty()) return@forEach
            val dash = piece.indexOf('-')
            if (dash > 0) {
                val start = piece.substring(0, dash).trim().toIntOrNull()
                val end = piece.substring(dash + 1).trim().toIntOrNull()
                if (start != null && end != null && start in 1..30 && end in start..30) {
                    for (week in start..end) out += week
                }
            } else {
                piece.toIntOrNull()?.takeIf { it in 1..30 }?.let { out += it }
            }
        }
        return out.toList()
    }

    private fun parseCourse(div: String, weekday: Int, rowUnit: Int, strict: Boolean): QingguoCourse? {
        val lines = linesOf(div)
        if (lines.isEmpty()) return null
        val bold = boldName(div)
        val name = bold?.takeIf { it.isNotBlank() }
            ?: lines.first().takeIf { it.length >= 2 && !it.contains("[") }
            ?: return null
        val info = if (strict) lines.singleOrNull(onlineTimePattern::matches)
            else lines.firstOrNull { it.contains('[') && it.contains(']') }
        if (strict && info == null) return null
        val units = info?.let {
            Regex("\\[\\s*([0-9][0-9,\\-]*)\\s*节?\\s*]").find(it)?.groupValues?.get(1)
        }
        val periods = if (strict) units?.let { parseStrictRanges(it, 30) }.orEmpty()
            else units?.let { parseInts(it) }.orEmpty()
        val weeksRaw = info?.substringBefore('[')?.trim().orEmpty()
        val odd = weeksRaw.contains("单")
        val even = weeksRaw.contains("双")
        var weeks = if (strict) parseStrictRanges(weeksRaw.filterNot { it in "周单双" || it.isWhitespace() }, 30).orEmpty()
            else parseWeeks(weeksRaw)
        if (strict && (weeks.isEmpty() || periods.isEmpty() || periods != (periods.first()..periods.last()).toList() ||
                (odd && even))) return null
        if (weeks.isEmpty()) weeks = (1..18).toList()
        if (odd) weeks = weeks.filter { it % 2 == 1 }
        if (even) weeks = weeks.filter { it % 2 == 0 }
        if (strict && weeks.isEmpty()) return null
        val fallbackStart = (rowUnit * 2 - 1).coerceAtLeast(1)
        val start = periods.firstOrNull() ?: fallbackStart
        val end = periods.lastOrNull() ?: (start + 1)
        val others = lines.filter { it != name && it != info }
        val room = others.lastOrNull { line ->
            line.contains("楼") || line.contains("室") || line.contains("教") ||
                line.contains("馆") || line.contains("中心") || line.contains("区") ||
                line.any { it.isDigit() }
        }
        val teacher = others.firstOrNull { it != room && it.length in 2..12 && !it.any { ch -> ch.isDigit() } }
        return QingguoCourse(
            name = name,
            teacher = teacher,
            room = room,
            weeks = weeks,
            weekday = weekday,
            startUnit = start,
            endUnit = end.coerceAtLeast(start),
        )
    }

    private val onlineTimePattern = Regex("""[\d,\-\s周单双]+\[\s*[\d,\-]+\s*节?\s*]""")

    private fun parseStrictRanges(value: String, limit: Int): List<Int>? {
        val entries = mutableSetOf<Int>()
        for (part in value.split(',')) {
            val ends = part.split('-')
            if (ends.size > 2) return null
            val start = ends.first().toIntOrNull() ?: return null
            val end = ends.last().toIntOrNull() ?: return null
            if (start !in 1..limit || end !in start..limit) return null
            entries.addAll(start..end)
        }
        return entries.sorted()
    }

    private fun parseInts(raw: String): List<Int> {
        val out = mutableListOf<Int>()
        raw.split(',').forEach { part ->
            val piece = part.trim()
            val dash = piece.indexOf('-')
            if (dash > 0) {
                val start = piece.substring(0, dash).trim().toIntOrNull()
                val end = piece.substring(dash + 1).trim().toIntOrNull()
                if (start != null && end != null) {
                    for (unit in start..end) out += unit
                }
            } else {
                piece.toIntOrNull()?.let { out += it }
            }
        }
        return out
    }

    private fun linesOf(div: String): List<String> {
        val marked = div.replace(Regex("(?i)<br\\s*/?>"), "\u00a7")
        return stripTags(marked).split('\u00a7').map { decodeEntities(it).trim() }.filter { it.isNotEmpty() }
    }

    private fun boldName(div: String): String? {
        val match = Regex("(?is)<font[^>]*font-weight[^>]*>(.*?)</font>").find(div) ?: return null
        return decodeEntities(stripTags(match.groupValues[1])).trim().takeIf { it.isNotEmpty() }
    }

    private fun courseDivs(cell: String): List<String> {
        return splitTags(cell, "div").filter { div ->
            val style = attr(div, "style").orEmpty()
            style.contains("padding-bottom:5px") || boldName(div) != null
        }
    }

    private fun selectTable(html: String, allowFallback: Boolean): String? {
        val tables = splitTags(html, "table")
        if (tables.isEmpty()) return null
        fun idOf(table: String) = attr(table, "id")
        fun classOf(table: String) = classNames(table)
        tables.firstOrNull { idOf(it) == "mytable" }?.let { return it }
        tables.firstOrNull { idOf(it) == "kb" }?.let { return it }
        tables.firstOrNull { classOf(it).contains("kbtable") }?.let { return it }
        if (!allowFallback) return null
        return tables.maxByOrNull { splitTags(it, "td").count { cell -> classNames(cell).contains("td") } }
            ?.takeIf { splitTags(it, "td").any { cell -> classNames(cell).contains("td") } }
    }

    private fun splitTags(html: String, tag: String): List<String> {
        val out = mutableListOf<String>()
        val open = Regex("(?i)<$tag\\b[^>]*>")
        val close = Regex("(?i)</$tag>")
        var index = 0
        while (index < html.length) {
            val start = open.find(html, index) ?: break
            var depth = 1
            var cursor = start.range.last + 1
            var end = -1
            while (cursor < html.length && depth > 0) {
                val nextOpen = open.find(html, cursor)
                val nextClose = close.find(html, cursor) ?: break
                if (nextOpen != null && nextOpen.range.first < nextClose.range.first) {
                    depth += 1
                    cursor = nextOpen.range.last + 1
                } else {
                    depth -= 1
                    cursor = nextClose.range.last + 1
                    if (depth == 0) end = nextClose.range.last
                }
            }
            if (end < 0) break
            out += html.substring(start.range.first, end + 1)
            index = end + 1
        }
        return out
    }

    private fun attr(tagHtml: String, name: String): String? {
        val head = tagHtml.substringBefore('>').substringAfter('<')
        val match = Regex("(?i)\\b$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").find(head) ?: return null
        return match.groupValues.drop(2).firstOrNull { it.isNotEmpty() }
    }

    private fun classNames(tagHtml: String): Set<String> =
        attr(tagHtml, "class").orEmpty().split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()

    private fun textOf(html: String): String = decodeEntities(stripTags(html)).replace(Regex("\\s+"), " ").trim()

    private fun stripTags(html: String): String = html.replace(Regex("(?is)<[^>]+>"), " ")

    private fun decodeEntities(text: String): String = text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&#160;", " ")
}
