package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.CashQuestApplication
import com.example.core.model.AlertType
import com.example.core.model.AnswerState
import com.example.core.model.DiscoveryTaskType
import com.example.core.model.EligibilityClass
import com.example.core.model.EvidenceCategory
import com.example.core.model.EvidenceClassification
import com.example.core.model.GeoStatus
import com.example.core.model.RedemptionStatus
import com.example.data.database.ConsumerReportEntity
import com.example.data.database.DiscoveryEventEntity
import com.example.data.database.DiscoveryQueueEntity
import com.example.data.database.EligibilityRuleEntity
import com.example.data.database.GameEntity
import com.example.data.database.GeographicRestrictionEntity
import com.example.data.database.PayoutEvidenceEntity
import com.example.data.database.PlatformEntity
import com.example.data.database.PromotionEntity
import com.example.data.database.RedemptionMethodEntity
import com.example.data.database.RedemptionRecordEntity
import com.example.data.database.ScoreSnapshotEntity
import com.example.data.database.SourceDocumentEntity
import com.example.data.database.UserAlertEntity
import com.example.data.database.UserSavedSearchEntity
import com.example.data.database.VerificationRecordEntity
import com.example.data.preferences.RadarSettings
import com.example.data.preferences.RankingWeights
import com.example.engine.discovery.DiscoveryProgress
import com.example.engine.discovery.DiscoveryWorker
import com.example.engine.export.ReportExporter
import com.example.engine.geography.GeographyEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardMetrics(
    val totalDiscovered: Int = 0,
    val qualifyingCount: Int = 0,
    val verifiedFreeEntryCount: Int = 0,
    val documentedRedemptionsCount: Int = 0,
    val newLast7DaysCount: Int = 0,
    val expiringPromosCount: Int = 0,
    val needsVerificationCount: Int = 0,
    val geoAlertsCount: Int = 0
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CashQuestApplication
    private val repo = app.container.repository

    val platforms: StateFlow<List<PlatformEntity>> = repo.platforms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val games: StateFlow<List<GameEntity>> = repo.games
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val promotions: StateFlow<List<PromotionEntity>> = repo.promotions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val evidence: StateFlow<List<PayoutEvidenceEntity>> = repo.evidence
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports: StateFlow<List<ConsumerReportEntity>> = repo.reports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sources: StateFlow<List<SourceDocumentEntity>> = repo.sources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val geoRestrictions: StateFlow<List<GeographicRestrictionEntity>> = repo.geoRestrictions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val redemptionMethods: StateFlow<List<RedemptionMethodEntity>> = repo.redemptionMethods
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val discoveryEvents: StateFlow<List<DiscoveryEventEntity>> = repo.discoveryEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val discoveryQueue: StateFlow<List<DiscoveryQueueEntity>> = repo.discoveryQueue
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSearches: StateFlow<List<UserSavedSearchEntity>> = repo.savedSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alerts: StateFlow<List<UserAlertEntity>> = repo.alerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadAlertCount: StateFlow<Int> = repo.unreadAlertCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val redemptionRecords: StateFlow<List<RedemptionRecordEntity>> = repo.redemptionRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<RadarSettings> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RadarSettings())

    val discoveryProgress: StateFlow<DiscoveryProgress> = repo.discoveryProgress

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun postMessage(message: String) {
        _toastMessage.value = message
    }

    fun computeMetrics(
        allPlatforms: List<PlatformEntity>,
        allEvidence: List<PayoutEvidenceEntity>,
        allPromos: List<PromotionEntity>,
        allGeos: List<GeographicRestrictionEntity>,
        userStateCode: String
    ): DashboardMetrics {
        val sevenDaysAgo = System.currentTimeMillis() - 7L * 24L * 3600L * 1000L
        val verifiedPayoutPlatformIds = allEvidence
            .filter { !it.isSyndicatedDuplicate && it.evidenceCategory == EvidenceCategory.SUCCESSFUL_WITHDRAWAL.name && it.isPositive == true }
            .map { it.platformId }
            .toSet()
        val restrictedHere = allGeos
            .filter { it.stateCode.equals(userStateCode, true) && it.participationStatus == GeoStatus.RESTRICTED.name }
            .map { it.platformId }
            .toSet()
        return DashboardMetrics(
            totalDiscovered = allPlatforms.size,
            qualifyingCount = allPlatforms.count { EligibilityClass.fromName(it.eligibilityClass).qualifiesForPrimaryRanking },
            verifiedFreeEntryCount = allPlatforms.count { it.eligibilityClass == EligibilityClass.CLASS_A.name },
            documentedRedemptionsCount = verifiedPayoutPlatformIds.size,
            newLast7DaysCount = allPlatforms.count { it.firstDiscoveredAt >= sevenDaysAgo },
            expiringPromosCount = allPromos.count { it.isExpiringSoon && !it.isExpired },
            needsVerificationCount = allPlatforms.count { it.eligibilityClass == EligibilityClass.CLASS_E.name },
            geoAlertsCount = restrictedHere.size
        )
    }

    fun geoStatusFor(platformId: String, stateCode: String, allGeos: List<GeographicRestrictionEntity>): GeoStatus {
        val match = allGeos.firstOrNull { it.platformId == platformId && it.stateCode.equals(stateCode, true) }
        return if (match != null) GeoStatus.fromName(match.participationStatus) else GeoStatus.UNKNOWN
    }

    // Platform detail streams
    fun observePlatform(id: String): Flow<PlatformEntity?> = repo.observePlatform(id)
    fun observeRules(platformId: String): Flow<List<EligibilityRuleEntity>> = repo.observeEligibilityRules(platformId)
    fun observePlatformEvidence(platformId: String): Flow<List<PayoutEvidenceEntity>> = repo.observePlatformEvidence(platformId)
    fun observePlatformReports(platformId: String): Flow<List<ConsumerReportEntity>> = repo.observePlatformReports(platformId)
    fun observePlatformPromos(platformId: String): Flow<List<PromotionEntity>> = repo.observePlatformPromotions(platformId)
    fun observePlatformGames(platformId: String): Flow<List<GameEntity>> = repo.observePlatformGames(platformId)
    fun observePlatformGeo(platformId: String): Flow<List<GeographicRestrictionEntity>> = repo.observePlatformGeo(platformId)
    fun observePlatformMethods(platformId: String): Flow<List<RedemptionMethodEntity>> = repo.observePlatformMethods(platformId)
    fun observePlatformSources(platformId: String): Flow<List<SourceDocumentEntity>> = repo.observePlatformSources(platformId)
    fun observePlatformHistory(platformId: String): Flow<List<ScoreSnapshotEntity>> = repo.observePlatformHistory(platformId)
    fun observePlatformVerifications(platformId: String): Flow<List<VerificationRecordEntity>> = repo.observePlatformVerifications(platformId)

    // Discovery actions
    fun runDiscoveryScan(taskType: DiscoveryTaskType = DiscoveryTaskType.NEW_DISCOVERY) {
        viewModelScope.launch {
            val res = repo.runDiscoveryScan(taskType)
            _toastMessage.value = res.lastMessage
        }
    }

    fun populateDefaultSeeds() {
        viewModelScope.launch {
            val count = repo.populateDefaultSeeds()
            _toastMessage.value = "Auto-populated $count public HTTPS seed URLs into the discovery queue."
        }
    }

    fun restoreDefaultProviders() {
        viewModelScope.launch {
            repo.settingsStore.updateProviders(
                ddgEnabled = true,
                rssEnabled = true,
                customRss = com.example.engine.discovery.SeedDirectory.defaultRssFeedsText(),
                customQueries = com.example.engine.discovery.SeedDirectory.defaultSeedQueriesText()
            )
            repo.populateDefaultSeeds()
            _toastMessage.value = "Restored default RSS feeds, seed queries, and queue URLs."
        }
    }

    fun loadSweepstakesCatalog() {
        viewModelScope.launch {
            val added = repo.loadSweepstakesCatalogUnverified()
            val queued = repo.populateDefaultSeeds()
            _toastMessage.value = "Loaded $added new platform(s) as Class E (Unverified) & ensured $queued queue URLs."
        }
    }

    fun requeueFailedUrls() {
        viewModelScope.launch {
            repo.requeueFailed()
            _toastMessage.value = "Re-queued failed URLs for retry."
        }
    }

    fun clearCompletedQueue() {
        viewModelScope.launch {
            repo.clearCompletedQueue()
            _toastMessage.value = "Cleared completed URLs from queue."
        }
    }

    fun updateAutoScanOnLaunch(enabled: Boolean) {
        viewModelScope.launch {
            repo.settingsStore.updateAutoScan(enabled)
            _toastMessage.value = if (enabled) "Auto-scan on launch enabled." else "Auto-scan on launch disabled."
        }
    }

    fun updateOutboundDiscovery(enabled: Boolean) {
        viewModelScope.launch {
            repo.settingsStore.updateOutboundDiscovery(enabled)
            _toastMessage.value = if (enabled) "Outbound link discovery enabled." else "Outbound link discovery disabled."
        }
    }

    fun cancelDiscovery() = repo.cancelDiscovery()

    fun crawlUrl(rawUrl: String, onSuccess: (String) -> Unit = {}) {
        viewModelScope.launch {
            repo.crawlSingleUrl(rawUrl)
                .onSuccess { outcome ->
                    _toastMessage.value = if (outcome.isNewPlatform) {
                        "Discovered & audited new platform from HTTPS source."
                    } else {
                        "Updated intelligence record from HTTPS source."
                    }
                    onSuccess(outcome.platformId)
                }
                .onFailure { err ->
                    _toastMessage.value = "Crawl failed: ${err.message}"
                }
        }
    }

    fun addManualPlatform(
        brandName: String,
        officialWebsite: String,
        operatingCompany: String?,
        minCashoutUsd: Double?,
        processingEstimate: String?,
        freeEntrySummary: String?,
        dailyCreditsSummary: String?,
        termsUrl: String?,
        notes: String?,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.registerManualPlatformResearch(
                brandName, officialWebsite, operatingCompany, minCashoutUsd,
                processingEstimate, freeEntrySummary, dailyCreditsSummary, termsUrl, notes
            ).onSuccess { id ->
                _toastMessage.value = "Added $brandName to research database."
                onCreated(id)
            }.onFailure { err ->
                _toastMessage.value = err.message ?: "Could not save platform."
            }
        }
    }

    fun updateEligibilityRule(
        platformId: String,
        questionNumber: Int,
        answer: AnswerState,
        summary: String,
        sourceUrl: String?
    ) {
        viewModelScope.launch {
            repo.updateEligibilityRule(platformId, questionNumber, answer, summary, sourceUrl)
                .onSuccess { _toastMessage.value = "Updated eligibility rule Q$questionNumber." }
                .onFailure { _toastMessage.value = it.message }
        }
    }

    fun addEvidence(
        platformId: String,
        title: String,
        summary: String,
        sourceUrl: String,
        classification: EvidenceClassification,
        category: EvidenceCategory,
        isPositive: Boolean?,
        amountUsd: Double?,
        processingDays: Double?
    ) {
        viewModelScope.launch {
            repo.addPayoutEvidence(platformId, title, summary, sourceUrl, classification, category, isPositive, amountUsd, processingDays)
                .onSuccess { _toastMessage.value = "Evidence recorded & platform rescored." }
                .onFailure { _toastMessage.value = it.message }
        }
    }

    fun addConsumerReport(
        platformId: String,
        reportType: String,
        summary: String,
        sourceName: String,
        sourceUrl: String,
        severity: String
    ) {
        viewModelScope.launch {
            repo.addConsumerReport(platformId, reportType, summary, sourceName, sourceUrl, severity)
                .onSuccess { _toastMessage.value = "Consumer report recorded." }
                .onFailure { _toastMessage.value = it.message }
        }
    }

    fun saveGeoStatus(
        platformId: String,
        stateCode: String,
        participation: GeoStatus,
        redemption: GeoStatus,
        note: String?,
        sourceUrl: String?
    ) {
        viewModelScope.launch {
            repo.saveGeoRestriction(platformId, stateCode, participation, redemption, note, sourceUrl)
                .onSuccess { _toastMessage.value = "Updated geographic rule for $stateCode." }
                .onFailure { _toastMessage.value = it.message }
        }
    }

    fun addRedemptionMethod(platformId: String, method: String, minCashout: Double?, time: String?, fees: String?) {
        viewModelScope.launch {
            repo.addRedemptionMethod(platformId, method, minCashout, time, fees)
            _toastMessage.value = "Saved redemption method."
        }
    }

    fun saveRedemptionRecord(
        existingId: String?,
        platformName: String,
        gameTitle: String,
        reportedWinningsUsd: Double,
        method: String,
        amountRequestedUsd: Double,
        amountReceivedUsd: Double?,
        processingHours: Double?,
        status: RedemptionStatus,
        plainNotes: String,
        attachmentUri: Uri?
    ) {
        viewModelScope.launch {
            repo.savePersonalRedemption(
                existingId, platformName, gameTitle, reportedWinningsUsd, method,
                amountRequestedUsd, amountReceivedUsd, processingHours, status, plainNotes, attachmentUri
            ).onSuccess {
                _toastMessage.value = "Personal redemption record encrypted & saved locally."
            }.onFailure {
                _toastMessage.value = it.message
            }
        }
    }

    fun deleteRedemptionRecord(id: String) {
        viewModelScope.launch { repo.deletePersonalRedemption(id) }
    }

    fun saveSearch(name: String, queryText: String, filterJson: String) {
        viewModelScope.launch {
            repo.saveSearch(name, queryText, filterJson)
            _toastMessage.value = "Saved search \"$name\"."
        }
    }

    fun deleteSavedSearch(id: String) {
        viewModelScope.launch { repo.deleteSavedSearch(id) }
    }

    fun markAlertRead(id: String) {
        viewModelScope.launch { repo.markAlertRead(id) }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch { repo.markAllAlertsRead() }
    }

    // Export actions
    fun exportCsv() {
        viewModelScope.launch {
            runCatching {
                val file = ReportExporter.exportCsv(app, platforms.value, evidence.value)
                ReportExporter.shareFile(app, file, "text/csv")
            }.onFailure { _toastMessage.value = "CSV export failed: ${it.message}" }
        }
    }

    fun exportJson() {
        viewModelScope.launch {
            runCatching {
                val file = ReportExporter.exportJson(app, platforms.value, evidence.value)
                ReportExporter.shareFile(app, file, "application/json")
            }.onFailure { _toastMessage.value = "JSON export failed: ${it.message}" }
        }
    }

    fun exportPdf() {
        viewModelScope.launch {
            runCatching {
                val file = ReportExporter.exportPdf(app, platforms.value, evidence.value)
                ReportExporter.shareFile(app, file, "application/pdf")
            }.onFailure { _toastMessage.value = "PDF export failed: ${it.message}" }
        }
    }

    // Settings actions
    fun updateUserState(stateCode: String) {
        viewModelScope.launch {
            repo.updateUserStateAndRescore(stateCode)
            _toastMessage.value = "Geographic filter set to $stateCode. Scores updated."
        }
    }

    fun detectLocationState() {
        viewModelScope.launch {
            val code = GeographyEngine.detectStateCodeFromCoarseLocation(app)
            if (code != null) {
                repo.updateUserStateAndRescore(code)
                _toastMessage.value = "Detected state: $code (via coarse device location)."
            } else {
                _toastMessage.value = "Unable to resolve state from coarse location. Please choose manually."
            }
        }
    }

    fun updateWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            repo.settingsStore.updateWifiOnly(enabled)
            val s = repo.settingsStore.getCurrent()
            DiscoveryWorker.schedulePeriodic(app, enabled, s.discoveryIntervalHours, s.promoCheckIntervalHours, s.termsCheckIntervalHours, s.reassessmentIntervalDays)
        }
    }

    fun updateIntervals(discHours: Long, promoHours: Long, termsHours: Long, reassessDays: Long) {
        viewModelScope.launch {
            repo.settingsStore.updateIntervals(discHours, promoHours, termsHours, reassessDays)
            val s = repo.settingsStore.getCurrent()
            DiscoveryWorker.schedulePeriodic(app, s.wifiOnlyBackground, discHours, promoHours, termsHours, reassessDays)
            _toastMessage.value = "Background discovery schedule updated."
        }
    }

    fun updateCrawlLimits(maxPages: Int, dataMb: Int, retentionDays: Int) {
        viewModelScope.launch {
            repo.settingsStore.updateCrawlLimits(maxPages, dataMb, retentionDays)
            repo.applyRetentionPolicy()
            _toastMessage.value = "Crawl limits and retention updated."
        }
    }

    fun updateProviders(ddg: Boolean, rss: Boolean, customRss: String, customQueries: String) {
        viewModelScope.launch {
            repo.settingsStore.updateProviders(ddg, rss, customRss, customQueries)
            _toastMessage.value = "Search provider configuration saved."
        }
    }

    fun updateWeights(weights: RankingWeights) {
        viewModelScope.launch {
            repo.updateWeightsAndRescore(weights)
            _toastMessage.value = "Ranking weights normalized & scores recalculated."
        }
    }

    fun toggleAlertType(type: AlertType, enabled: Boolean) {
        viewModelScope.launch { repo.settingsStore.toggleAlertType(type, enabled) }
    }

    fun updateBackendUrl(url: String) {
        viewModelScope.launch {
            repo.settingsStore.updateBackendUrl(url)
            _toastMessage.value = if (url.isBlank()) "Switched to standalone local mode." else "Backend endpoint saved."
        }
    }

    fun syncBackend() {
        viewModelScope.launch {
            repo.syncWithOptionalBackend()
                .onSuccess { _toastMessage.value = it }
                .onFailure { _toastMessage.value = it.message }
        }
    }
}
