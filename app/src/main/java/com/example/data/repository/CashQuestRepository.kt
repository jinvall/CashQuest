package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.core.model.AlertType
import com.example.core.model.AnswerState
import com.example.core.model.DiscoveryTaskType
import com.example.core.model.EvidenceCategory
import com.example.core.model.EvidenceClassification
import com.example.core.model.GeoStatus
import com.example.core.model.RedemptionStatus
import com.example.core.model.VerificationStatus
import com.example.core.security.CryptoVault
import com.example.core.security.UrlValidator
import com.example.data.database.AppDatabase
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
import com.example.data.network.BackendClientFactory
import com.example.data.preferences.RadarSettings
import com.example.data.preferences.RankingWeights
import com.example.data.preferences.SettingsStore
import com.example.engine.discovery.DiscoveryEngine
import com.example.engine.discovery.DiscoveryProgress
import com.example.engine.eligibility.EligibilityEngine
import com.example.engine.geography.GeographyEngine
import com.example.engine.payout.PayoutIntelligenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

class CashQuestRepository(
    private val context: Context,
    private val db: AppDatabase,
    val settingsStore: SettingsStore,
    private val discoveryEngine: DiscoveryEngine
) {
    val platforms: Flow<List<PlatformEntity>> = db.platformDao().observeAll()
    val games: Flow<List<GameEntity>> = db.gameDao().observeAll()
    val promotions: Flow<List<PromotionEntity>> = db.promotionDao().observeAll()
    val evidence: Flow<List<PayoutEvidenceEntity>> = db.payoutEvidenceDao().observeAll()
    val reports: Flow<List<ConsumerReportEntity>> = db.consumerReportDao().observeAll()
    val sources: Flow<List<SourceDocumentEntity>> = db.sourceDocumentDao().observeAll()
    val geoRestrictions: Flow<List<GeographicRestrictionEntity>> = db.geographicRestrictionDao().observeAll()
    val redemptionMethods: Flow<List<RedemptionMethodEntity>> = db.redemptionMethodDao().observeAll()
    val discoveryEvents: Flow<List<DiscoveryEventEntity>> = db.discoveryEventDao().observeRecent()
    val discoveryQueue: Flow<List<DiscoveryQueueEntity>> = db.discoveryQueueDao().observeAll()
    val savedSearches: Flow<List<UserSavedSearchEntity>> = db.savedSearchDao().observeAll()
    val alerts: Flow<List<UserAlertEntity>> = db.userAlertDao().observeAll()
    val unreadAlertCount: Flow<Int> = db.userAlertDao().observeUnreadCount()
    val redemptionRecords: Flow<List<RedemptionRecordEntity>> = db.redemptionRecordDao().observeAll()
    val settings: Flow<RadarSettings> = settingsStore.settingsFlow
    val discoveryProgress: StateFlow<DiscoveryProgress> = discoveryEngine.progress

    fun observePlatform(id: String): Flow<PlatformEntity?> = db.platformDao().observeById(id)
    fun observeEligibilityRules(platformId: String): Flow<List<EligibilityRuleEntity>> = db.eligibilityRuleDao().observeForPlatform(platformId)
    fun observePlatformEvidence(platformId: String): Flow<List<PayoutEvidenceEntity>> = db.payoutEvidenceDao().observeForPlatform(platformId)
    fun observePlatformReports(platformId: String): Flow<List<ConsumerReportEntity>> = db.consumerReportDao().observeForPlatform(platformId)
    fun observePlatformPromotions(platformId: String): Flow<List<PromotionEntity>> = db.promotionDao().observeForPlatform(platformId)
    fun observePlatformGames(platformId: String): Flow<List<GameEntity>> = db.gameDao().observeForPlatform(platformId)
    fun observePlatformGeo(platformId: String): Flow<List<GeographicRestrictionEntity>> = db.geographicRestrictionDao().observeForPlatform(platformId)
    fun observePlatformMethods(platformId: String): Flow<List<RedemptionMethodEntity>> = db.redemptionMethodDao().observeForPlatform(platformId)
    fun observePlatformSources(platformId: String): Flow<List<SourceDocumentEntity>> = db.sourceDocumentDao().observeForPlatform(platformId)
    fun observePlatformHistory(platformId: String): Flow<List<ScoreSnapshotEntity>> = db.scoreSnapshotDao().observeForPlatform(platformId)
    fun observePlatformVerifications(platformId: String): Flow<List<VerificationRecordEntity>> = db.verificationRecordDao().observeForPlatform(platformId)

    suspend fun runDiscoveryScan(taskType: DiscoveryTaskType = DiscoveryTaskType.NEW_DISCOVERY): DiscoveryProgress =
        discoveryEngine.runAutonomousScan(taskType)

    suspend fun populateDefaultSeeds(): Int = discoveryEngine.ensureDefaultQueuePopulated()

    suspend fun requeueFailed() = discoveryEngine.requeueFailed()

    suspend fun clearCompletedQueue() = discoveryEngine.clearCompleted()

    /**
     * Loads real public sweepstakes platform domains strictly as CLASS_E (Unverified)
     * records awaiting live crawling and documented evidence — never fabricates payouts.
     */
    suspend fun loadSweepstakesCatalogUnverified(): Int {
        val now = System.currentTimeMillis()
        val settings = settingsStore.getCurrent()
        var added = 0
        val uniqueByDomain = com.example.engine.discovery.SeedDirectory.PLATFORM_URLS
            .groupBy { UrlValidator.extractDomain(it.url) }
        uniqueByDomain.forEach { (domain, entries) ->
            val primary = entries.firstOrNull { !it.label.contains("Rules", true) } ?: entries.first()
            val rules = entries.firstOrNull { it.label.contains("Rules", true) }?.url
            val existing = db.platformDao().getByDomain(domain)
            if (existing == null) {
                val pid = UrlValidator.stableId("plat", domain)
                db.platformDao().upsert(
                    PlatformEntity(
                        id = pid,
                        brandName = primary.label,
                        officialWebsite = "https://$domain",
                        canonicalDomain = domain,
                        gameCategoriesCsv = "SWEEPSTAKES_SLOTS",
                        eligibilityClass = "CLASS_E",
                        eligibilityReason = "Catalog URL loaded for live inspection. Crawl official rules and verify independent payout evidence before ranking.",
                        verificationStatus = VerificationStatus.UNDER_INVESTIGATION.name,
                        termsUrl = rules,
                        sweepstakesRulesUrl = rules,
                        firstDiscoveredAt = now,
                        lastUpdatedAt = now
                    )
                )
                db.eligibilityRuleDao().upsertAll(EligibilityEngine.buildDefaultUnknownRules(pid, rules ?: "https://$domain"))
                discoveryEngine.rescorePlatform(pid, settings.userStateCode, "Catalog seed loaded (unverified)")
                added++
            }
        }
        if (added > 0) {
            discoveryEngine.logEvent(
                eventType = "CATALOG_SEEDED",
                title = "Loaded $added sweepstakes platform URL(s)",
                detail = "Added strictly as Class E (Unverified) targets awaiting live terms crawl & payout evidence."
            )
        }
        return added
    }

    fun cancelDiscovery() = discoveryEngine.requestCancel()

    suspend fun crawlSingleUrl(url: String): Result<DiscoveryEngine.IngestOutcome> =
        discoveryEngine.inspectAndIngestUrl(url, "Manual URL Investigation")

    suspend fun registerManualPlatformResearch(
        brandName: String,
        officialWebsite: String,
        operatingCompany: String?,
        minCashoutUsd: Double?,
        processingEstimate: String?,
        freeEntrySummary: String?,
        dailyCreditsSummary: String?,
        termsUrl: String?,
        notes: String?
    ): Result<String> {
        val cleanName = brandName.trim()
        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Brand name is required."))
        val normalizedUrl = UrlValidator.normalizeUrl(officialWebsite)
            ?: return Result.failure(IllegalArgumentException("Enter a valid public HTTPS website URL."))
        val domain = UrlValidator.extractDomain(normalizedUrl)
        val platformId = UrlValidator.stableId("plat", domain)
        val now = System.currentTimeMillis()
        val settings = settingsStore.getCurrent()

        val existing = db.platformDao().getByDomain(domain)
        val entity = (existing ?: PlatformEntity(
            id = platformId,
            brandName = cleanName,
            officialWebsite = "https://$domain",
            canonicalDomain = domain,
            firstDiscoveredAt = now
        )).copy(
            brandName = cleanName,
            operatingCompany = operatingCompany?.trim()?.ifEmpty { null } ?: existing?.operatingCompany,
            minCashoutUsd = minCashoutUsd ?: existing?.minCashoutUsd,
            publishedProcessingEstimate = processingEstimate?.trim()?.ifEmpty { null } ?: existing?.publishedProcessingEstimate,
            freeEntryMethodsSummary = freeEntrySummary?.trim()?.ifEmpty { null } ?: existing?.freeEntryMethodsSummary,
            dailyCreditsSummary = dailyCreditsSummary?.trim()?.ifEmpty { null } ?: existing?.dailyCreditsSummary,
            termsUrl = termsUrl?.trim()?.takeIf { UrlValidator.isSafeHttpsUrl(it) } ?: existing?.termsUrl,
            lastUpdatedAt = now
        )
        db.platformDao().upsert(entity)

        if (db.eligibilityRuleDao().getForPlatformOnce(platformId).isEmpty()) {
            db.eligibilityRuleDao().upsertAll(EligibilityEngine.buildDefaultUnknownRules(platformId, normalizedUrl))
        }

        if (!notes.isNullOrBlank()) {
            db.verificationRecordDao().upsert(
                VerificationRecordEntity(
                    id = UrlValidator.stableId("ver", "$platformId:$now"),
                    platformId = platformId,
                    verificationType = "MANUAL_RESEARCH_ENTRY",
                    previousStatus = existing?.verificationStatus,
                    newStatus = VerificationStatus.UNDER_INVESTIGATION.name,
                    notes = notes.trim(),
                    sourceUrl = normalizedUrl,
                    verifiedAt = now
                )
            )
        }

        discoveryEngine.rescorePlatform(platformId, settings.userStateCode, "Manual research entry")
        discoveryEngine.logEvent(
            platformId = platformId,
            platformName = cleanName,
            eventType = "MANUAL_PLATFORM_ADDED",
            title = "Research record created: $cleanName",
            detail = "Registered $domain for eligibility & payout auditing.",
            sourceUrl = normalizedUrl
        )
        return Result.success(platformId)
    }

    suspend fun updateEligibilityRule(
        platformId: String,
        questionNumber: Int,
        answerState: AnswerState,
        evidenceSummary: String,
        sourceUrl: String?
    ): Result<Unit> {
        val questionText = EligibilityEngine.MANDATORY_QUESTIONS.firstOrNull { it.first == questionNumber }?.second
            ?: return Result.failure(IllegalArgumentException("Invalid question number"))
        val cleanSource = sourceUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanSource != null && !UrlValidator.isSafeHttpsUrl(cleanSource)) {
            return Result.failure(IllegalArgumentException("Source URL must be a valid HTTPS URL."))
        }
        db.eligibilityRuleDao().upsertAll(
            listOf(
                EligibilityRuleEntity(
                    id = UrlValidator.stableId("elig", "$platformId:$questionNumber"),
                    platformId = platformId,
                    questionNumber = questionNumber,
                    questionText = questionText,
                    answerState = answerState.name,
                    evidenceSummary = evidenceSummary.trim().ifEmpty { "User-audited eligibility answer." },
                    sourceUrl = cleanSource,
                    updatedAt = System.currentTimeMillis()
                )
            )
        )
        val settings = settingsStore.getCurrent()
        discoveryEngine.rescorePlatform(platformId, settings.userStateCode, "Eligibility Q$questionNumber updated to ${answerState.label}")
        return Result.success(Unit)
    }

    suspend fun addPayoutEvidence(
        platformId: String,
        title: String,
        summary: String,
        sourceUrl: String,
        classification: EvidenceClassification,
        category: EvidenceCategory,
        isPositive: Boolean?,
        amountUsd: Double?,
        processingDays: Double?
    ): Result<Unit> {
        if (title.trim().length < 3 || summary.trim().length < 5) {
            return Result.failure(IllegalArgumentException("Provide a clear title and summary."))
        }
        val normalizedSource = UrlValidator.normalizeUrl(sourceUrl)
            ?: return Result.failure(IllegalArgumentException("Provide a valid public HTTPS source URL."))
        val fingerprint = PayoutIntelligenceEngine.buildEvidenceFingerprint(platformId, normalizedSource, summary)
        val existing = db.payoutEvidenceDao().getByFingerprint(fingerprint)
        val now = System.currentTimeMillis()

        db.payoutEvidenceDao().upsert(
            PayoutEvidenceEntity(
                id = UrlValidator.stableId("ev", "$fingerprint:$now"),
                platformId = platformId,
                title = title.trim(),
                summary = summary.trim(),
                sourceUrl = normalizedSource,
                evidenceClassification = classification.name,
                evidenceCategory = category.name,
                verificationStatus = if (classification == EvidenceClassification.INDEPENDENT_VERIFIED) {
                    VerificationStatus.VERIFIED.name
                } else {
                    VerificationStatus.PARTIALLY_VERIFIED.name
                },
                confidenceLevel = classification.baseWeight,
                isPositive = isPositive,
                amountUsd = amountUsd,
                processingDaysReported = processingDays,
                collectedAt = now,
                fingerprintHash = fingerprint,
                isSyndicatedDuplicate = existing != null
            )
        )

        val settings = settingsStore.getCurrent()
        val updated = discoveryEngine.rescorePlatform(platformId, settings.userStateCode, "Evidence logged: ${title.trim()}")
        discoveryEngine.emitAlert(
            platformId = platformId,
            type = if (isPositive == false) AlertType.NEGATIVE_REPORT else AlertType.NEW_PAYOUT_EVIDENCE,
            title = "Evidence logged: ${updated.brandName}",
            message = "${classification.label} — ${title.trim()}",
            sourceUrl = normalizedSource
        )
        return Result.success(Unit)
    }

    suspend fun addConsumerReport(
        platformId: String,
        reportType: String,
        summary: String,
        sourceName: String,
        sourceUrl: String,
        severity: String
    ): Result<Unit> {
        val normUrl = UrlValidator.normalizeUrl(sourceUrl)
            ?: return Result.failure(IllegalArgumentException("Valid HTTPS source URL required."))
        val now = System.currentTimeMillis()
        db.consumerReportDao().upsert(
            ConsumerReportEntity(
                id = UrlValidator.stableId("rep", "$platformId:$normUrl:$now"),
                platformId = platformId,
                reportType = reportType.trim().ifEmpty { "Complaint" },
                summary = summary.trim(),
                sourceName = sourceName.trim().ifEmpty { UrlValidator.extractDomain(normUrl) },
                sourceUrl = normUrl,
                severity = severity,
                isResolved = false,
                reportedAt = now,
                collectedAt = now
            )
        )
        val settings = settingsStore.getCurrent()
        discoveryEngine.rescorePlatform(platformId, settings.userStateCode, "Consumer report added")
        return Result.success(Unit)
    }

    suspend fun saveGeoRestriction(
        platformId: String,
        stateCode: String,
        participationStatus: GeoStatus,
        redemptionStatus: GeoStatus,
        note: String?,
        sourceUrl: String?
    ): Result<Unit> {
        val state = GeographyEngine.findState(stateCode)
            ?: return Result.failure(IllegalArgumentException("Unknown US state code."))
        db.geographicRestrictionDao().upsertAll(
            listOf(
                GeographicRestrictionEntity(
                    id = UrlValidator.stableId("geo", "$platformId:${state.code}"),
                    platformId = platformId,
                    stateCode = state.code,
                    stateName = state.name,
                    participationStatus = participationStatus.name,
                    promoEntryStatus = participationStatus.name,
                    redemptionStatus = redemptionStatus.name,
                    legalUncertaintyNote = note?.trim()?.ifEmpty { null } ?: state.commonlyRestrictedNote,
                    sourceUrl = sourceUrl?.trim()?.takeIf { UrlValidator.isSafeHttpsUrl(it) },
                    updatedAt = System.currentTimeMillis()
                )
            )
        )
        val settings = settingsStore.getCurrent()
        discoveryEngine.rescorePlatform(platformId, settings.userStateCode, "Geographic status updated for ${state.code}")
        return Result.success(Unit)
    }

    suspend fun addRedemptionMethod(
        platformId: String,
        methodName: String,
        minCashoutUsd: Double?,
        publishedTime: String?,
        feeDescription: String?
    ) {
        db.redemptionMethodDao().upsertAll(
            listOf(
                RedemptionMethodEntity(
                    id = UrlValidator.stableId("rm", "$platformId:${methodName.lowercase()}"),
                    platformId = platformId,
                    methodName = methodName.trim(),
                    minCashoutUsd = minCashoutUsd,
                    publishedProcessingTime = publishedTime?.trim()?.ifEmpty { null },
                    feeDescription = feeDescription?.trim()?.ifEmpty { null },
                    updatedAt = System.currentTimeMillis()
                )
            )
        )
        if (minCashoutUsd != null) {
            val p = db.platformDao().getById(platformId)
            if (p != null && (p.minCashoutUsd == null || minCashoutUsd < p.minCashoutUsd)) {
                db.platformDao().upsert(p.copy(minCashoutUsd = minCashoutUsd, lastUpdatedAt = System.currentTimeMillis()))
                discoveryEngine.rescorePlatform(platformId, settingsStore.getCurrent().userStateCode, "Redemption method added")
            }
        }
    }

    suspend fun savePersonalRedemption(
        existingId: String?,
        platformName: String,
        gameTitle: String,
        reportedWinningsUsd: Double,
        redemptionMethod: String,
        amountRequestedUsd: Double,
        amountReceivedUsd: Double?,
        processingHours: Double?,
        status: RedemptionStatus,
        plainNotes: String,
        attachmentUri: Uri?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(platformName.trim().isNotEmpty()) { "Platform name is required." }
            val localPath = attachmentUri?.let { copyAttachmentToPrivateStorage(it) }
            val encryptedNotes = CryptoVault.encrypt(plainNotes.trim())
            val now = System.currentTimeMillis()
            val id = existingId ?: UrlValidator.stableId("rr", "$platformName:$gameTitle:$now")
            db.redemptionRecordDao().upsert(
                RedemptionRecordEntity(
                    id = id,
                    platformName = platformName.trim(),
                    gameTitle = gameTitle.trim().ifEmpty { "General" },
                    participationDate = now,
                    reportedWinningsUsd = reportedWinningsUsd.coerceAtLeast(0.0),
                    redemptionRequestDate = if (status != RedemptionStatus.NOT_REQUESTED) now else null,
                    redemptionMethod = redemptionMethod.trim().ifEmpty { "Unspecified" },
                    amountRequestedUsd = amountRequestedUsd.coerceAtLeast(0.0),
                    amountReceivedUsd = amountReceivedUsd?.coerceAtLeast(0.0),
                    processingTimeHours = processingHours?.coerceAtLeast(0.0),
                    status = status.name,
                    encryptedNotes = encryptedNotes,
                    attachmentLocalPath = localPath,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun deletePersonalRedemption(id: String) = db.redemptionRecordDao().deleteById(id)

    suspend fun saveSearch(name: String, queryText: String, filterJson: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        db.savedSearchDao().upsert(
            UserSavedSearchEntity(
                id = UrlValidator.stableId("srch", "$clean:$queryText"),
                name = clean,
                queryText = queryText.trim(),
                filterJson = filterJson
            )
        )
    }

    suspend fun deleteSavedSearch(id: String) = db.savedSearchDao().deleteById(id)

    suspend fun markAlertRead(id: String) = db.userAlertDao().markRead(id)
    suspend fun markAllAlertsRead() = db.userAlertDao().markAllRead()

    suspend fun syncWithOptionalBackend(): Result<String> {
        val settings = settingsStore.getCurrent()
        val url = settings.backendBaseUrl.trim()
        if (url.isEmpty()) {
            return Result.failure(IllegalStateException("No optional backend server URL configured. Running in standalone local mode."))
        }
        val api = BackendClientFactory.createApi(url)
            ?: return Result.failure(IllegalArgumentException("Backend URL must be a valid public HTTPS endpoint."))
        return runCatching {
            val health = api.health()
            val sync = api.sync(settings.lastSyncTimestamp)
            val now = System.currentTimeMillis()
            sync.platforms.forEach { dto ->
                val domain = dto.canonical_domain.ifEmpty { UrlValidator.extractDomain(dto.official_website) }
                db.platformDao().upsert(
                    PlatformEntity(
                        id = dto.id.ifEmpty { UrlValidator.stableId("plat", domain) },
                        brandName = dto.brand_name,
                        officialWebsite = dto.official_website,
                        canonicalDomain = domain,
                        ownershipInfo = dto.ownership_info,
                        operatingCompany = dto.operating_company,
                        countryOfOperation = dto.country_of_operation,
                        gameCategoriesCsv = dto.game_categories.joinToString(","),
                        eligibilityClass = dto.eligibility_class,
                        eligibilityReason = dto.eligibility_reason,
                        verificationStatus = dto.verification_status,
                        minCashoutUsd = dto.min_cashout_usd,
                        publishedProcessingEstimate = dto.published_processing_estimate,
                        freeEntryMethodsSummary = dto.free_entry_methods_summary,
                        mailInEntryAvailable = dto.mail_in_entry_available,
                        kycRequired = dto.kyc_required,
                        termsUrl = dto.terms_url,
                        lastUpdatedAt = if (dto.updated_at > 0L) dto.updated_at else now
                    )
                )
            }
            sync.evidence.forEach { ev ->
                val fp = PayoutIntelligenceEngine.buildEvidenceFingerprint(ev.platform_id, ev.source_url, ev.summary)
                db.payoutEvidenceDao().upsert(
                    PayoutEvidenceEntity(
                        id = ev.id,
                        platformId = ev.platform_id,
                        title = ev.title,
                        summary = ev.summary,
                        sourceUrl = ev.source_url,
                        evidenceClassification = ev.evidence_classification,
                        evidenceCategory = ev.evidence_category,
                        isPositive = ev.is_positive,
                        amountUsd = ev.amount_usd,
                        collectedAt = if (ev.collected_at > 0L) ev.collected_at else now,
                        fingerprintHash = fp
                    )
                )
            }
            sync.platforms.forEach { dto ->
                val pid = dto.id.ifEmpty { UrlValidator.stableId("plat", dto.canonical_domain) }
                discoveryEngine.rescorePlatform(pid, settings.userStateCode, "Backend sync")
            }
            settingsStore.recordSyncTimestamp(sync.server_time.takeIf { it > 0L } ?: now)
            "Synced ${sync.platforms.size} platform(s) and ${sync.evidence.size} evidence record(s) (${health.status})."
        }
    }

    suspend fun updateUserStateAndRescore(stateCode: String) {
        settingsStore.updateUserState(stateCode)
        val all = db.platformDao().getAllOnce()
        all.forEach { p ->
            discoveryEngine.rescorePlatform(p.id, stateCode, "User state changed to $stateCode")
        }
    }

    suspend fun updateWeightsAndRescore(weights: RankingWeights) {
        settingsStore.updateWeights(weights)
        val stateCode = settingsStore.getCurrent().userStateCode
        db.platformDao().getAllOnce().forEach { p ->
            discoveryEngine.rescorePlatform(p.id, stateCode, "Ranking weights updated")
        }
    }

    suspend fun applyRetentionPolicy() {
        val days = settingsStore.getCurrent().retentionDays.toLong()
        val cutoff = System.currentTimeMillis() - (days * 24L * 3600L * 1000L)
        db.discoveryEventDao().deleteOlderThan(cutoff)
        db.userAlertDao().deleteOlderThan(cutoff)
    }

    private fun copyAttachmentToPrivateStorage(uri: Uri): String? {
        return runCatching {
            val dir = File(context.filesDir, "redemption_docs").apply { mkdirs() }
            val dest = File(dir, "doc_${System.currentTimeMillis()}.bin")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            dest.absolutePath
        }.getOrNull()
    }
}
