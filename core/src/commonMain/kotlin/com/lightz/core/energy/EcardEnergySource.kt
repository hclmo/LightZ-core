package com.lightz.core.energy

import com.lightz.core.ecard.EcardClient

/** 一卡通电费只读源：按房间号查询照明/空调分表余额；未授权或读取失败返回 null，不猜测电量。 */
class EcardEnergySource(
    private val ecard: EcardClient,
    private val accessToken: suspend () -> String?,
) : EnergySource {
    override suspend fun readKwh(binding: EnergyBinding): Double? {
        val token = accessToken() ?: return null
        return runCatching { ecard.fetchEnergyQuantity(token, binding.roomId) }.getOrNull()
    }
}
