package com.lightz.core.service

import com.lightz.core.access.AccessMode
import com.lightz.core.access.AccessPolicy
import com.lightz.core.access.AccessRoute
import com.lightz.core.storage.CardStore
import com.lightz.core.storage.EnergyStore
import com.lightz.core.storage.FocusStore
import com.lightz.core.storage.KeyValueStore
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.ScheduleStore

/**
 * LightZ SDK 门面：App 只接触这一个入口。
 *
 * 每个实例绑定一个账号作用域；切换账号先 close() 再新建。
 */
class LightZClient(
    scheduleStore: ScheduleStore,
    focusStore: FocusStore,
    cardStore: CardStore,
    energyStore: EnergyStore,
    private val keyValue: KeyValueStore,
    private val network: NetworkClient? = null,
    timetableSource: TimetableSource? = null,
    cardSource: CardSource? = null,
    private val zoneOffsetMinutes: Int = 480,
) {
    val schedule = ScheduleRepository(scheduleStore, timetableSource)
    val agenda = AgendaService(scheduleStore)
    val focus = FocusService(focusStore)
    val card = CardRepository(cardStore, cardSource, zoneOffsetMinutes)
    val energy = EnergyRepository(energyStore, zoneOffsetMinutes)

    private var accessMode = AccessMode.AUTO
    private var closed = false

    fun accessMode(): AccessMode = accessMode

    suspend fun setAccessMode(mode: AccessMode) {
        accessMode = mode
        keyValue.putString(KEY_ACCESS_MODE, mode.name)
    }

    suspend fun loadAccessMode() {
        accessMode = keyValue.getString(KEY_ACCESS_MODE)
            ?.let { runCatching { AccessMode.valueOf(it) }.getOrNull() }
            ?: AccessMode.AUTO
    }

    fun currentRoute(campusAvailable: Boolean? = null): AccessRoute =
        AccessPolicy.defaultRoute(accessMode, campusAvailable)

    fun close() {
        closed = true
    }

    fun isClosed(): Boolean = closed

    companion object {
        private const val KEY_ACCESS_MODE = "access.mode"
    }
}
