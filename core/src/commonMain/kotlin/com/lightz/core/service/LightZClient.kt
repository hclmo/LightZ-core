package com.lightz.core.service

import com.lightz.core.access.AccessMode
import com.lightz.core.access.AccessPolicy
import com.lightz.core.access.AccessRoute
import com.lightz.core.preferences.Appearance
import com.lightz.core.storage.CardStore
import com.lightz.core.storage.EnergyStore
import com.lightz.core.storage.FocusStore
import com.lightz.core.storage.KeyValueStore
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.ScheduleStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * LightZ SDK 门面：App 只接触这一个入口。
 *
 * 每个实例绑定一个账号作用域；切换账号先 signOut() 再新建。
 */
class LightZClient(
    private val scheduleStore: ScheduleStore,
    private val focusStore: FocusStore,
    private val cardStore: CardStore,
    private val energyStore: EnergyStore,
    private val keyValue: KeyValueStore,
    private val network: NetworkClient? = null,
    timetableSource: TimetableSource? = null,
    cardSource: CardSource? = null,
    private val zoneOffsetMinutes: Int = 480,
    includePlans: Boolean = true,
) {
    val schedule = ScheduleRepository(scheduleStore, timetableSource, includePlans)
    val agenda = AgendaService(scheduleStore, schedule)
    val focus = FocusService(focusStore)
    val card = CardRepository(cardStore, cardSource, zoneOffsetMinutes)
    val energy = EnergyRepository(energyStore, zoneOffsetMinutes)

    private var accessMode = AccessMode.AUTO
    private val signOutLock = Mutex()
    private var signedOut = false

    fun accessMode(): AccessMode = accessMode

    suspend fun setAccessMode(mode: AccessMode) = schedule.writes.write {
        keyValue.putString(KEY_ACCESS_MODE, mode.name)
        accessMode = mode
    }

    suspend fun loadAccessMode() = schedule.writes.write {
        accessMode = keyValue.getString(KEY_ACCESS_MODE)
            ?.let { runCatching { AccessMode.valueOf(it) }.getOrNull() }
            ?: AccessMode.AUTO
    }

    fun currentRoute(campusAvailable: Boolean? = null): AccessRoute =
        AccessPolicy.defaultRoute(accessMode, campusAvailable)

    fun close() {
        schedule.writes.close()
        focus.writes.close()
        card.writes.close()
        energy.writes.close()
    }

    suspend fun signOut() = signOutLock.withLock {
        if (signedOut) return@withLock
        close()
        schedule.writes.clear {
            scheduleStore.clearAccountData()
            keyValue.remove(KEY_ACCESS_MODE)
            keyValue.remove(Appearance.KEY)
            keyValue.remove("academic.owner")
            accessMode = AccessMode.AUTO
        }
        focus.writes.clear { focusStore.clear() }
        card.writes.clear { cardStore.clear() }
        energy.writes.clear { energyStore.clear() }
        signedOut = true
    }

    fun isClosed(): Boolean = schedule.writes.isClosed

    companion object {
        private const val KEY_ACCESS_MODE = "access.mode"
    }
}
