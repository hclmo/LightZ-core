package com.lightz.core.android

import android.content.Context
import androidx.room.Room
import com.lightz.core.android.db.LightZDatabase
import com.lightz.core.android.db.RoomCardStore
import com.lightz.core.android.db.RoomEnergyStore
import com.lightz.core.android.db.RoomFocusStore
import com.lightz.core.android.db.RoomScheduleStore
import com.lightz.core.android.storage.InMemoryCardStore
import com.lightz.core.android.storage.InMemoryEnergyStore
import com.lightz.core.android.storage.InMemoryFocusStore
import com.lightz.core.android.storage.DataStoreKeyValueStore
import com.lightz.core.android.storage.InMemoryKeyValueStore
import com.lightz.core.android.storage.InMemoryScheduleStore
import com.lightz.core.service.CardSource
import com.lightz.core.service.LightZClient
import com.lightz.core.service.TimetableSource
import com.lightz.core.storage.NetworkClient

object LightZFactory {
    private var database: LightZDatabase? = null

    private fun database(context: Context): LightZDatabase = synchronized(this) {
        database ?: Room.databaseBuilder(context, LightZDatabase::class.java, "lightz.db").build()
            .also { database = it }
    }

    fun inMemory(
        timetableSource: TimetableSource? = null,
        cardSource: CardSource? = null,
        network: NetworkClient? = null,
        zoneOffsetMinutes: Int = 480,
    ): LightZClient = LightZClient(
        scheduleStore = InMemoryScheduleStore(),
        focusStore = InMemoryFocusStore(),
        cardStore = InMemoryCardStore(),
        energyStore = InMemoryEnergyStore(),
        keyValue = InMemoryKeyValueStore(),
        network = network,
        timetableSource = timetableSource,
        cardSource = cardSource,
        zoneOffsetMinutes = zoneOffsetMinutes,
    )

    /** 生产版：Room 持久化。 */
    fun persistent(
        context: Context,
        timetableSource: TimetableSource? = null,
        cardSource: CardSource? = null,
        network: NetworkClient? = null,
        zoneOffsetMinutes: Int = 480,
        includePlans: Boolean = true,
    ): LightZClient {
        val app = context.applicationContext
        val db = database(app)
        return LightZClient(
            scheduleStore = RoomScheduleStore(db.scheduleDao()),
            focusStore = RoomFocusStore(db.focusDao()),
            cardStore = RoomCardStore(db.cardDao()),
            energyStore = RoomEnergyStore(db.energyDao()),
            keyValue = DataStoreKeyValueStore(app),
            network = network,
            timetableSource = timetableSource,
            cardSource = cardSource,
            zoneOffsetMinutes = zoneOffsetMinutes,
            includePlans = includePlans,
        )
    }
}
