package com.example

import android.app.Application
import android.content.Context
import com.example.data.database.AppDatabase
import com.example.data.preferences.SettingsStore
import com.example.data.repository.CashQuestRepository
import com.example.engine.alerts.NotificationHelper
import com.example.engine.discovery.DiscoveryEngine
import com.example.engine.discovery.DiscoveryWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val database: AppDatabase by lazy { AppDatabase.getInstance(context) }
    val settingsStore: SettingsStore by lazy { SettingsStore(context) }
    val notificationHelper: NotificationHelper by lazy { NotificationHelper(context) }
    val discoveryEngine: DiscoveryEngine by lazy {
        DiscoveryEngine(database, settingsStore, notificationHelper)
    }
    val repository: CashQuestRepository by lazy {
        CashQuestRepository(context, database, settingsStore, discoveryEngine)
    }
}

class CashQuestApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.ensureChannel()
        appScope.launch {
            runCatching {
                container.discoveryEngine.ensureDefaultQueuePopulated()
                val settings = container.settingsStore.getCurrent()
                DiscoveryWorker.schedulePeriodic(
                    context = this@CashQuestApplication,
                    wifiOnly = settings.wifiOnlyBackground,
                    discoveryHours = settings.discoveryIntervalHours,
                    promoHours = settings.promoCheckIntervalHours,
                    termsHours = settings.termsCheckIntervalHours,
                    reassessDays = settings.reassessmentIntervalDays
                )
                val sixHoursMs = 6L * 3600L * 1000L
                val isStale = System.currentTimeMillis() - settings.lastDiscoveryTimestamp > sixHoursMs
                if (settings.autoScanOnLaunch && isStale) {
                    DiscoveryWorker.triggerImmediate(this@CashQuestApplication, com.example.core.model.DiscoveryTaskType.NEW_DISCOVERY)
                }
                container.repository.applyRetentionPolicy()
            }
        }
    }
}
