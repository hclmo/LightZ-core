package com.lightz.core.preferences

enum class CourseTextMode { NAME_ROOM, NAME_TEACHER, NAME_ONLY, ROOM_ONLY }
enum class GridDensity { COMPACT, STANDARD, COMFORTABLE }
enum class CourseColorMode { COLORFUL, SINGLE }
enum class CoursePalettePreset { CANDY, PASTEL, VIVID }
enum class BlockBorder { NONE, SOLID, DASHED }
enum class DarkMode { SYSTEM, LIGHT, DARK }

data class UiPrefs(
    val showWeekend: Boolean = true,
    val blockBorder: BlockBorder = BlockBorder.DASHED,
    val courseTextMode: CourseTextMode = CourseTextMode.NAME_ROOM,
    val density: GridDensity = GridDensity.STANDARD,
    val liveOutlineEnabled: Boolean = true,
    val liveOutlineWidth: Int = 2,
    val colorMode: CourseColorMode = CourseColorMode.COLORFUL,
    val palettePreset: CoursePalettePreset = CoursePalettePreset.CANDY,
    val paletteBrightness: Int = 0,
    val enrollmentYearOverride: Int? = null,
    val backgroundOpacity: Float = 0.7f,
    val backgroundBlur: Float = 6f,
    val backgroundScrim: Float = 0.4f,
    val energyPricePerKwh: Float = 0.568f,
    val darkMode: DarkMode = DarkMode.SYSTEM,
) {
    val dayCount: Int get() = if (showWeekend) 7 else 5
}
