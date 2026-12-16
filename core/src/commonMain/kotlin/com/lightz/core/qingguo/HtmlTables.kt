package com.lightz.core.qingguo

/** 把 HTML 表格收成二维文本，供成绩、考试、空教室解析复用。 */
object HtmlTables {
    fun rows(html: String): List<List<String>> {
        val tables = split(html, "table")
        val table = tables.maxByOrNull { split(it, "tr").size } ?: return emptyList()
        return split(table, "tr").map { row ->
            split(row, "td").ifEmpty { split(row, "th") }.map { cell ->
                cell.replace(Regex("(?is)<[^>]+>"), " ")
                    .replace("&nbsp;", " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }
        }.filter { it.isNotEmpty() }
    }

    private fun split(html: String, tag: String): List<String> {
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
}
