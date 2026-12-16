package com.lightz.core.android.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * 电费采样调度骨架。未获准数据源前不访问接口，也不记录房间以外的个人数据。
 * 未绑定（空 roomId）时不入队。
 */
class EnergySamplingWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val roomId = inputData.getString(KEY_ROOM_ID).orEmpty()
        val accountType = inputData.getString(KEY_ACCOUNT_TYPE).orEmpty()
        if (roomId.isBlank() || accountType.isBlank()) return Result.failure()
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "lightz-energy-sample"
        const val KEY_ROOM_ID = "roomId"
        const val KEY_ACCOUNT_TYPE = "accountType"
        const val INTERVAL_HOURS = 6L

        fun schedule(context: Context, roomId: String, accountType: String) {
            if (roomId.isBlank() || accountType.isBlank()) {
                cancel(context)
                return
            }
            val request = PeriodicWorkRequestBuilder<EnergySamplingWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(KEY_ROOM_ID to roomId, KEY_ACCOUNT_TYPE to accountType))
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.REPLACE,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }
    }
}
