package com.lightz.core.android

import com.lightz.core.android.storage.InMemoryCardStore
import com.lightz.core.android.storage.InMemoryEnergyStore
import com.lightz.core.android.storage.InMemoryFocusStore
import com.lightz.core.android.storage.InMemoryKeyValueStore
import com.lightz.core.android.storage.InMemoryScheduleStore
import com.lightz.core.service.CardSource
import com.lightz.core.service.LightZClient
import com.lightz.core.service.TimetableSource
import com.lightz.core.storage.NetworkClient

/**
 * 创建 LightZClient 的工厂。
 *
 * 开发预览与测试用内存存储；生产环境后续替换为 Room/DataStore/Keystore 实现，
 * 工厂签名不变。
 */
object LightZFactory {

    /** 内存版：无需 Android Context，适合桌面预览与单元测试。 */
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
}
