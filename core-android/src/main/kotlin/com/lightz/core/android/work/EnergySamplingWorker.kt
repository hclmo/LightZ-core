package com.lightz.core.android.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lightz.core.energy.EnergyBinding
import com.lightz.core.energy.EnergySampleResult
import com.lightz.core.energy.EnergySource
import com.lightz.core.energy.EnergyStats
import com.lightz.core.service.EnergyRepository
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.concurrent.TimeUnit

class EnergySamplingSession(
    val repository: EnergyRepository,
    val source: EnergySource,
    val bindings: List<EnergyBinding>,
)

interface EnergySamplingProvider {
    val authorizedEnergySession: EnergySamplingSession?
    fun onLowEnergyBalance(binding: EnergyBinding)
}

class EnergySamplingWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val provider = applicationContext as? EnergySamplingProvider
        val session = provider?.authorizedEnergySession
        if (provider == null || session == null || session.bindings.isEmpty()) {
            cancel(applicationContext)
            return Result.failure()
        }
        var retry = false
        var unavailable = false
        for (binding in session.bindings) {
            val active = { !isStopped && provider.authorizedEnergySession === session }
            if (!active()) return Result.failure()
            try {
                when (session.repository.sampleIfDue(binding, session.source, System.currentTimeMillis(), active)) {
                    EnergySampleResult.LOW_BALANCE -> if (active()) provider.onLowEnergyBalance(binding)
                    EnergySampleResult.UNAVAILABLE -> unavailable = true
                    EnergySampleResult.SAVED, EnergySampleResult.NOT_DUE -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                retry = true
            } catch (_: Exception) {
                unavailable = true
            }
        }
        return when {
            retry && runAttemptCount < 2 -> Result.retry()
            retry || unavailable -> Result.failure()
            else -> Result.success()
        }
    }

    companion object {
        const val UNIQUE_NAME = "lightz-energy-sample"

        fun schedule(context: Context) {
            val provider = context.applicationContext as? EnergySamplingProvider
            if (provider?.authorizedEnergySession?.bindings.isNullOrEmpty()) {
                cancel(context)
                return
            }
            val request = PeriodicWorkRequestBuilder<EnergySamplingWorker>(EnergyStats.DENSE_INTERVAL_MS, TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }
    }
}
