package com.lightz.core.preferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.lightz.core.storage.KeyValueStore

enum class CourseTextMode { NAME_ROOM, NAME_TEACHER, NAME_ONLY, ROOM_ONLY }
enum class GridDensity { COMPACT, STANDARD, COMFORTABLE }
enum class CourseColorMode { COLORFUL, SINGLE }
enum class CoursePalettePreset { CANDY, PASTEL, VIVID }
enum class BlockBorder { NONE, SOLID, DASHED }
enum class DarkMode { SYSTEM, LIGHT, DARK }

@Serializable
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
    val showWidgetDetails: Boolean = false,
) {
    val dayCount: Int get() = if (showWeekend) 7 else 5
    fun normalized() = copy(
        liveOutlineWidth = liveOutlineWidth.coerceIn(1, 5),
        paletteBrightness = paletteBrightness.coerceIn(-50, 50),
        backgroundOpacity = backgroundOpacity.coerceIn(0f, 1f),
        backgroundBlur = backgroundBlur.coerceIn(0f, 30f),
        backgroundScrim = backgroundScrim.coerceIn(0f, 1f),
    )
}

class Appearance(private val store: KeyValueStore) {
    internal companion object {
        const val KEY = "appearance"
    }

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    suspend fun load(): UiPrefs {
        val raw = store.getString(KEY) ?: return UiPrefs()
        return runCatching { json.decodeFromString(UiPrefs.serializer(), raw).normalized() }.getOrDefault(UiPrefs())
    }
    suspend fun save(value: UiPrefs) = store.putString(KEY, json.encodeToString(UiPrefs.serializer(), value.normalized()))
}
