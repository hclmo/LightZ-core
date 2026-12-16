package com.lightz.core.profile

data class StudentProfile(
    val name: String = "",
    val studentId: String = "",
    val gender: String = "",
    val idCard: String = "",
    val examNo: String = "",
    val enrollDate: String = "",
    val major: String = "",
    val duration: String = "",
    val level: String = "",
    val department: String = "",
    val className: String = "",
    val sourceSchool: String = "",
) {
    fun isBlank(): Boolean = listOf(
        name, studentId, gender, idCard, examNo, enrollDate,
        major, duration, level, department, className, sourceSchool,
    ).all { it.isBlank() }
}

fun maskIdCard(value: String): String {
    if (value.length <= 10) return "*".repeat(value.length)
    return value.take(6) + "*".repeat(value.length - 10) + value.takeLast(4)
}

fun maskExamNo(value: String): String {
    if (value.length <= 8) return "*".repeat(value.length)
    return value.take(4) + "*".repeat(value.length - 8) + value.takeLast(4)
}
