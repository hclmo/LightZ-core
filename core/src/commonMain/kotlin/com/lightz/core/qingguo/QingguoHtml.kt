package com.lightz.core.qingguo

import com.lightz.core.profile.StudentProfile

/** 学籍页「标签 / 值」配对。对齐 ZZULIpocket QingguoProfileScraper.parse。 */
object ProfileCells {

    fun parse(cells: List<String>): StudentProfile {
        var profile = StudentProfile()
        var index = 0
        while (index < cells.size - 1) {
            val label = cells[index].replace(Regex("\\s+"), "")
            val value = cells[index + 1].trim()
            if (value.isNotEmpty()) {
                profile = when {
                    label == "学号" -> profile.copy(studentId = profile.studentId.ifBlank { value })
                    label == "姓名" -> profile.copy(name = profile.name.ifBlank { value })
                    label == "性别" -> profile.copy(gender = profile.gender.ifBlank { value })
                    label == "身份证号" -> profile.copy(idCard = profile.idCard.ifBlank { value })
                    label == "考生号" -> profile.copy(examNo = profile.examNo.ifBlank { value })
                    label.contains("入学时间") || label.contains("入学日期") || label.contains("报到日期") ->
                        profile.copy(enrollDate = profile.enrollDate.ifBlank { value })
                    label == "录取专业" || label == "专业" -> profile.copy(major = profile.major.ifBlank { value })
                    label == "学制" -> profile.copy(duration = profile.duration.ifBlank { value })
                    label.contains("培养层次") || label.contains("学历层次") || label == "层次" ->
                        profile.copy(level = profile.level.ifBlank { value })
                    label.contains("院(系)") || label.contains("院系") || label == "系部" || label == "学院" ->
                        profile.copy(department = profile.department.ifBlank { value })
                    label.contains("行政班级") || label == "班级" ->
                        profile.copy(className = profile.className.ifBlank { value })
                    label.contains("生源单位") || label.contains("生源学校") ->
                        profile.copy(sourceSchool = profile.sourceSchool.ifBlank { value })
                    else -> profile
                }
            }
            index++
        }
        return profile
    }
}

/** 空闲教室表：一行多组「教室、容量」。 */
object FreeRoomTable {

    data class RoomItem(val name: String, val capacity: String)

    fun parse(rows: List<List<String>>): List<RoomItem> {
        val rooms = mutableListOf<RoomItem>()
        rows.forEach { cells ->
            var index = 0
            while (index + 1 < cells.size) {
                val name = cells[index].trim()
                val capacity = cells[index + 1].trim()
                val header = name.isEmpty() || name == "教室" || capacity == "容量"
                if (!header && capacity.isNotEmpty() && capacity.all { it.isDigit() }) {
                    rooms += RoomItem(name, capacity)
                }
                index += 2
            }
        }
        return rooms
    }
}

object AccountDiscovery {
    private val patterns = listOf(
        Regex(""""xh"\s*[:=]\s*"(\d{10,14})""""),
        Regex("""[?&]xh=(\d{10,14})"""),
        Regex("""学号[^0-9]{0,60}(\d{10,14})"""),
        Regex("""(?i)id\s*=\s*["']xh["'][^>]*value\s*=\s*["'](\d{10,14})["']"""),
        Regex("""(?i)name\s*=\s*["']xh["'][^>]*value\s*=\s*["'](\d{10,14})["']"""),
        Regex("""(?i)value\s*=\s*["'](\d{10,14})["'][^>]*id\s*=\s*["']xh["']"""),
    )

    fun find(text: String): String? {
        for (pattern in patterns) {
            pattern.find(text)?.groupValues?.get(1)?.let { return it }
        }
        return null
    }
}
