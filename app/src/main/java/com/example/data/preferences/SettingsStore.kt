package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AlertType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "cashquest_settings")

data class RankingWeights(
    val freeParticipation: Double = 0.25,
    val payoutReliability: Double = 0.25,
    val redemptionAccessibility: Double = 0.15,
    val promoValue: Double = 0.10,
    val geoEligibility: Double = 0.10,
    val evidenceQuality: Double = 0.10,
    val termsTransparency: Double = 0.05
) {
    fun normalized(): RankingWeights {
        val sum = (freeParticipation + payoutReliability + redemptionAccessibility +
            promoValue + geoEligibility + evidenceQuality + termsTransparency)
            .takeIf { it > 0.0 } ?: 1.0
        return RankingWeights(
            freeParticipation = freeParticipation / sum,
            payoutReliability = payoutReliability / sum,
            redemptionAccessibility = redemptionAccessibility / sum,
            promoValue = promoValue / sum,
            geoEligibility = geoEligibility / sum,
            evidenceQuality = evidenceQuality / sum,
            termsTransparency = termsTransparency / sum
        )
    }

    fun toJson(): String =
        """{"freeParticipation":$freeParticipation,"payoutReliability":$payoutReliability,"redemptionAccessibility":$redemptionAccessibility,"promoValue":$promoValue,"geoEligibility":$geoEligibility,"evidenceQuality":$evidenceQuality,"termsTransparency":$termsTransparency}"""
}

data class RadarSettings(
    val userStateCode: String = "WA",
    val wifiOnlyBackground: Boolean = true,
    val discoveryIntervalHours: Long = 6L,
    val promoCheckIntervalHours: Long = 12L,
    val termsCheckIntervalHours: Long = 24L,
    val reassessmentIntervalDays: Long = 7L,
    val maxPagesPerRun: Int = 12,
    val dataLimitMbPerDay: Int = 25,
    val retentionDays: Int = 90,
    val backendBaseUrl: String = "",
    val enableDuckDuckGoProvider: Boolean = true,
    val enableRssFeedProvider: Boolean = true,
    val autoScanOnLaunch: Boolean = true,
    val outboundDiscoveryEnabled: Boolean = true,
    val customRssFeeds: String = com.example.engine.discovery.SeedDirectory.defaultRssFeedsText(),
    val customSeedQueries: String = com.example.engine.discovery.SeedDirectory.defaultSeedQueriesText(),
    val sourcePriorityOrder: String = "OFFICIAL_DOCS,INDEPENDENT_REVIEWS,REGULATORY,COMMUNITIES",
    val rankingWeights: RankingWeights = RankingWeights(),
    val enabledAlertTypes: Set<String> = AlertType.entries.map { it.name }.toSet(),
    val lastSyncTimestamp: Long = 0L,
    val lastDiscoveryTimestamp: Long = 0L,
    val disclaimerAccepted: Boolean = false
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val USER_STATE = stringPreferencesKey("user_state_code")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_bg")
        val DISCOVERY_HOURS = longPreferencesKey("discovery_interval_hours")
        val PROMO_HOURS = longPreferencesKey("promo_check_hours")
        val TERMS_HOURS = longPreferencesKey("terms_check_hours")
        val REASSESS_DAYS = longPreferencesKey("reassess_days")
        val MAX_PAGES = intPreferencesKey("max_pages_per_run")
        val DATA_LIMIT_MB = intPreferencesKey("data_limit_mb")
        val RETENTION_DAYS = intPreferencesKey("retention_days")
        val BACKEND_URL = stringPreferencesKey("backend_base_url")
        val DDG_ENABLED = booleanPreferencesKey("provider_ddg_enabled")
        val RSS_ENABLED = booleanPreferencesKey("provider_rss_enabled")
        val AUTO_SCAN_LAUNCH = booleanPreferencesKey("auto_scan_on_launch")
        val OUTBOUND_DISCOVERY = booleanPreferencesKey("outbound_discovery_enabled")
        val CUSTOM_RSS = stringPreferencesKey("custom_rss_feeds")
        val CUSTOM_QUERIES = stringPreferencesKey("custom_seed_queries")
        val SOURCE_PRIORITY = stringPreferencesKey("source_priority")
        val W_FREE = doublePreferencesKey("w_free")
        val W_PAYOUT = doublePreferencesKey("w_payout")
        val W_REDEMPTION = doublePreferencesKey("w_redemption")
        val W_PROMO = doublePreferencesKey("w_promo")
        val W_GEO = doublePreferencesKey("w_geo")
        val W_EVIDENCE = doublePreferencesKey("w_evidence")
        val W_TERMS = doublePreferencesKey("w_terms")
        val ENABLED_ALERTS = stringSetPreferencesKey("enabled_alert_types")
        val LAST_SYNC = longPreferencesKey("last_sync_ts")
        val LAST_DISCOVERY = longPreferencesKey("last_discovery_ts")
        val DISCLAIMER_ACCEPTED = booleanPreferencesKey("disclaimer_accepted")
    }

    val settingsFlow: Flow<RadarSettings> = context.dataStore.data.map { prefs ->
        RadarSettings(
            userStateCode = prefs[Keys.USER_STATE] ?: "WA",
            wifiOnlyBackground = prefs[Keys.WIFI_ONLY] ?: true,
            discoveryIntervalHours = prefs[Keys.DISCOVERY_HOURS] ?: 6L,
            promoCheckIntervalHours = prefs[Keys.PROMO_HOURS] ?: 12L,
            termsCheckIntervalHours = prefs[Keys.TERMS_HOURS] ?: 24L,
            reassessmentIntervalDays = prefs[Keys.REASSESS_DAYS] ?: 7L,
            maxPagesPerRun = prefs[Keys.MAX_PAGES] ?: 16,
            dataLimitMbPerDay = prefs[Keys.DATA_LIMIT_MB] ?: 40,
            retentionDays = prefs[Keys.RETENTION_DAYS] ?: 90,
            backendBaseUrl = prefs[Keys.BACKEND_URL] ?: "",
            enableDuckDuckGoProvider = prefs[Keys.DDG_ENABLED] ?: true,
            enableRssFeedProvider = prefs[Keys.RSS_ENABLED] ?: true,
            autoScanOnLaunch = prefs[Keys.AUTO_SCAN_LAUNCH] ?: true,
            outboundDiscoveryEnabled = prefs[Keys.OUTBOUND_DISCOVERY] ?: true,
            customRssFeeds = prefs[Keys.CUSTOM_RSS]?.takeIf { it.isNotBlank() }
                ?: com.example.engine.discovery.SeedDirectory.defaultRssFeedsText(),
            customSeedQueries = prefs[Keys.CUSTOM_QUERIES]?.takeIf { it.isNotBlank() }
                ?: com.example.engine.discovery.SeedDirectory.defaultSeedQueriesText(),
            sourcePriorityOrder = prefs[Keys.SOURCE_PRIORITY]
                ?: "OFFICIAL_DOCS,INDEPENDENT_REVIEWS,REGULATORY,COMMUNITIES",
            rankingWeights = RankingWeights(
                freeParticipation = prefs[Keys.W_FREE] ?: 0.25,
                payoutReliability = prefs[Keys.W_PAYOUT] ?: 0.25,
                redemptionAccessibility = prefs[Keys.W_REDEMPTION] ?: 0.15,
                promoValue = prefs[Keys.W_PROMO] ?: 0.10,
                geoEligibility = prefs[Keys.W_GEO] ?: 0.10,
                evidenceQuality = prefs[Keys.W_EVIDENCE] ?: 0.10,
                termsTransparency = prefs[Keys.W_TERMS] ?: 0.05
            ),
            enabledAlertTypes = prefs[Keys.ENABLED_ALERTS]
                ?: AlertType.entries.map { it.name }.toSet(),
            lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L,
            lastDiscoveryTimestamp = prefs[Keys.LAST_DISCOVERY] ?: 0L,
            disclaimerAccepted = prefs[Keys.DISCLAIMER_ACCEPTED] ?: false
        )
    }

    suspend fun getCurrent(): RadarSettings = settingsFlow.first()

    suspend fun updateUserState(stateCode: String) {
        context.dataStore.edit { it[Keys.USER_STATE] = stateCode.uppercase() }
    }

    suspend fun updateWifiOnly(wifiOnly: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY] = wifiOnly }
    }

    suspend fun updateAutoScan(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SCAN_LAUNCH] = enabled }
    }

    suspend fun updateOutboundDiscovery(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OUTBOUND_DISCOVERY] = enabled }
    }

    suspend fun updateIntervals(discoveryHours: Long, promoHours: Long, termsHours: Long, reassessDays: Long) {
        context.dataStore.edit {
            it[Keys.DISCOVERY_HOURS] = discoveryHours.coerceIn(1L, 168L)
            it[Keys.PROMO_HOURS] = promoHours.coerceIn(1L, 168L)
            it[Keys.TERMS_HOURS] = termsHours.coerceIn(1L, 336L)
            it[Keys.REASSESS_DAYS] = reassessDays.coerceIn(1L, 90L)
        }
    }

    suspend fun updateCrawlLimits(maxPages: Int, dataLimitMb: Int, retentionDays: Int) {
        context.dataStore.edit {
            it[Keys.MAX_PAGES] = maxPages.coerceIn(1, 100)
            it[Keys.DATA_LIMIT_MB] = dataLimitMb.coerceIn(5, 500)
            it[Keys.RETENTION_DAYS] = retentionDays.coerceIn(7, 365)
        }
    }

    suspend fun updateBackendUrl(url: String) {
        context.dataStore.edit { it[Keys.BACKEND_URL] = url.trim() }
    }

    suspend fun updateProviders(ddgEnabled: Boolean, rssEnabled: Boolean, customRss: String, customQueries: String) {
        context.dataStore.edit {
            it[Keys.DDG_ENABLED] = ddgEnabled
            it[Keys.RSS_ENABLED] = rssEnabled
            it[Keys.CUSTOM_RSS] = customRss.trim()
            it[Keys.CUSTOM_QUERIES] = customQueries.trim()
        }
    }

    suspend fun updateWeights(weights: RankingWeights) {
        val norm = weights.normalized()
        context.dataStore.edit {
            it[Keys.W_FREE] = norm.freeParticipation
            it[Keys.W_PAYOUT] = norm.payoutReliability
            it[Keys.W_REDEMPTION] = norm.redemptionAccessibility
            it[Keys.W_PROMO] = norm.promoValue
            it[Keys.W_GEO] = norm.geoEligibility
            it[Keys.W_EVIDENCE] = norm.evidenceQuality
            it[Keys.W_TERMS] = norm.termsTransparency
        }
    }

    suspend fun toggleAlertType(type: AlertType, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_ALERTS] ?: AlertType.entries.map { it.name }.toSet()
            prefs[Keys.ENABLED_ALERTS] = if (enabled) current + type.name else current - type.name
        }
    }

    suspend fun recordDiscoveryTimestamp(ts: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[Keys.LAST_DISCOVERY] = ts }
    }

    suspend fun recordSyncTimestamp(ts: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[Keys.LAST_SYNC] = ts }
    }
}
