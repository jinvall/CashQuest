package com.example.engine.discovery

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.CashQuestApplication
import com.example.core.model.DiscoveryTaskType
import java.util.concurrent.TimeUnit

class DiscoveryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CashQuestApplication ?: return Result.failure()
        val taskName = inputData.getString(KEY_TASK_TYPE) ?: DiscoveryTaskType.NEW_DISCOVERY.name
        val taskType = DiscoveryTaskType.entries.firstOrNull { it.name == taskName }
            ?: DiscoveryTaskType.NEW_DISCOVERY
        return runCatching {
            app.container.discoveryEngine.runAutonomousScan(taskType)
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_TASK_TYPE = "task_type"
        private const val WORK_DISCOVERY = "cq_periodic_discovery_6h"
        private const val WORK_PROMO = "cq_periodic_promo_12h"
        private const val WORK_TERMS = "cq_periodic_terms_24h"
        private const val WORK_REASSESS = "cq_periodic_reassess_7d"
        private const val WORK_MANUAL = "cq_manual_scan"

        fun schedulePeriodic(
            context: Context,
            wifiOnly: Boolean,
            discoveryHours: Long = 6L,
            promoHours: Long = 12L,
            termsHours: Long = 24L,
            reassessDays: Long = 7L
        ) {
            val network = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(network)
                .setRequiresBatteryNotLow(true)
                .build()

            val wm = WorkManager.getInstance(context)

            wm.enqueueUniquePeriodicWork(
                WORK_DISCOVERY,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<DiscoveryWorker>(discoveryHours.coerceAtLeast(1L), TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(KEY_TASK_TYPE to DiscoveryTaskType.NEW_DISCOVERY.name))
                    .build()
            )
            wm.enqueueUniquePeriodicWork(
                WORK_PROMO,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<DiscoveryWorker>(promoHours.coerceAtLeast(1L), TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(KEY_TASK_TYPE to DiscoveryTaskType.PROMO_STATUS.name))
                    .build()
            )
            wm.enqueueUniquePeriodicWork(
                WORK_TERMS,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<DiscoveryWorker>(termsHours.coerceAtLeast(1L), TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(KEY_TASK_TYPE to DiscoveryTaskType.TERMS_REDEMPTION.name))
                    .build()
            )
            wm.enqueueUniquePeriodicWork(
                WORK_REASSESS,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<DiscoveryWorker>(reassessDays.coerceAtLeast(1L), TimeUnit.DAYS)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(KEY_TASK_TYPE to DiscoveryTaskType.FULL_REASSESSMENT.name))
                    .build()
            )
        }

        fun triggerImmediate(context: Context, taskType: DiscoveryTaskType = DiscoveryTaskType.NEW_DISCOVERY) {
            val request = OneTimeWorkRequestBuilder<DiscoveryWorker>()
                .setInputData(workDataOf(KEY_TASK_TYPE to taskType.name))
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
