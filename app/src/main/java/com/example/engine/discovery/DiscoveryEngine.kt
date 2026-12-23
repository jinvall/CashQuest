package com.example.engine.discovery

import com.example.core.model.AlertType
import com.example.core.model.AnswerState
import com.example.core.model.DiscoveryTaskType
import com.example.core.model.EvidenceCategory
import com.example.core.model.EvidenceClassification
import com.example.core.model.GeoStatus
import com.example.core.model.PromotionType
import com.example.core.model.VerificationStatus
import com.example.core.security.UrlValidator
import com.example.data.database.AppDatabase
import com.example.data.database.DiscoveryEventEntity
import com.example.data.database.DiscoveryQueueEntity
import com.example.data.database.EligibilityRuleEntity
import com.example.data.database.GeographicRestrictionEntity
import com.example.data.database.PayoutEvidenceEntity
import com.example.data.database.PlatformEntity
import com.example.data.database.PromotionEntity
import com.example.data.database.RedemptionMethodEntity
import com.example.data.database.ScoreSnapshotEntity
import com.example.data.database.SourceDocumentEntity
import com.example.data.database.UserAlertEntity
import com.example.data.database.VerificationRecordEntity
import com.example.data.preferences.SettingsStore
import com.example.engine.alerts.NotificationHelper
import com.example.engine.eligibility.EligibilityEngine
import com.example.engine.geography.GeographyEngine
import com.example.engine.payout.PayoutIntelligenceEngine
import com.example.engine.ranking.RankingEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class DiscoveryProgress(
    val isRunning: Boolean = false,
    val phase: String = "Idle",
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val discoveredPlatforms: Int = 0,
    val errorsCount: Int = 0,
    val lastMessage: String = "Ready for autonomous or manual URL discovery."
)

class DiscoveryEngine(
    private val db: AppDatabase,
    private val settingsStore: SettingsStore,
    private val notificationHelper: NotificationHelper,
    private val extractor: WebExtractor = WebExtractor()
) {
    private val _progress = MutableStateFlow(DiscoveryProgress())
    val progress: StateFlow<DiscoveryProgress> = _progress.asStateFlow()

    @Volatile
    private var cancelRequested = false

    fun requestCancel() {
        cancelRequested = true
    }

    suspend fun ensureDefaultQueuePopulated(): Int {
        val seeds = SeedDirectory.buildInitialQueueItems()
        db.discoveryQueueDao().enqueueAll(seeds)
        return seeds.size
    }

    suspend fun runAutonomousScan(
        taskType: DiscoveryTaskType = DiscoveryTaskType.NEW_DISCOVERY
    ): DiscoveryProgress {
        if (_progress.value.isRunning) return _progress.value
        cancelRequested = false
        val settings = settingsStore.getCurrent()
        val maxPages = settings.maxPagesPerRun.coerceIn(1, 50)
        val maxBytes = settings.dataLimitMbPerDay.coerceAtLeast(1) * 1024L * 1024L
        var bytesUsed = 0L
        var errors = 0
        var discovered = 0

        _progress.value = DiscoveryProgress(
            isRunning = true,
            phase = "Recovering queue & loading seeds",
            lastMessage = "Starting ${taskType.label}..."
        )

        db.discoveryQueueDao().recoverInterrupted()
        ensureDefaultQueuePopulated()

        val existingPlatforms = db.platformDao().getAllOnce()
        val existingBrands = existingPlatforms.map { it.brandName }

        // Step 1: Collect candidate URLs from enabled providers
        if (taskType == DiscoveryTaskType.NEW_DISCOVERY) {
            if (settings.enableDuckDuckGoProvider) {
                val queries = SearchQueryGenerator.generateQueries(
                    customSeedQueries = settings.customSeedQueries,
                    discoveredBrandNames = existingBrands,
                    maxQueries = 4
                )
                for (q in queries) {
                    if (cancelRequested) break
                    _progress.value = _progress.value.copy(
                        phase = "Searching public web",
                        lastMessage = "Query: $q"
                    )
                    val res = extractor.searchDuckDuckGoHtml(q, limit = 5)
                    res.onSuccess { hits ->
                        val items = hits.map { hit ->
                            DiscoveryQueueEntity(
                                id = UrlValidator.stableId("q", hit.url),
                                targetUrl = hit.url,
                                taskType = DiscoveryTaskType.NEW_DISCOVERY.name,
                                querySource = "${hit.provider}: $q",
                                priority = 2
                            )
                        }
                        db.discoveryQueueDao().enqueueAll(items)
                        logEvent(
                            eventType = "SEARCH_QUERY",
                            title = "Search completed (${hits.size} hits)",
                            detail = "Query \"$q\" returned ${hits.size} public HTTPS URLs via ${hits.firstOrNull()?.provider ?: "DuckDuckGo"}.",
                            isError = false
                        )
                    }.onFailure { err ->
                        errors++
                        logEvent(
                            eventType = "PROVIDER_ERROR",
                            title = "Search provider unavailable",
                            detail = "Query \"$q\" failed: ${err.message ?: "Network error"}",
                            isError = true
                        )
                    }
                }
            }

            if (settings.enableRssFeedProvider && settings.customRssFeeds.isNotBlank()) {
                val feeds = settings.customRssFeeds.lines().map { it.trim() }.filter { it.isNotEmpty() }
                for (feed in feeds) {
                    if (cancelRequested) break
                    extractor.fetchRssFeed(feed, limit = 8).onSuccess { hits ->
                        val items = hits.map { hit ->
                            DiscoveryQueueEntity(
                                id = UrlValidator.stableId("q", hit.url),
                                targetUrl = hit.url,
                                taskType = DiscoveryTaskType.NEW_DISCOVERY.name,
                                querySource = "RSS: $feed",
                                priority = 3
                            )
                        }
                        db.discoveryQueueDao().enqueueAll(items)
                    }.onFailure { err ->
                        errors++
                        logEvent(
                            eventType = "RSS_ERROR",
                            title = "RSS feed error",
                            detail = "$feed → ${err.message ?: "Fetch failed"}",
                            sourceUrl = feed,
                            isError = true
                        )
                    }
                }
            }
        } else {
            // Enqueue existing platforms for re-verification / promo / terms checks
            existingPlatforms.take(maxPages).forEach { platform ->
                db.discoveryQueueDao().enqueue(
                    DiscoveryQueueEntity(
                        id = UrlValidator.stableId("q", "${taskType.name}:${platform.officialWebsite}"),
                        targetUrl = platform.termsUrl ?: platform.officialWebsite,
                        taskType = taskType.name,
                        querySource = "Scheduled ${taskType.label}",
                        priority = 2
                    )
                )
            }
        }

        // Step 2: Process pending queue respecting crawl limits & data cap
        val pending = db.discoveryQueueDao().getPending(limit = maxPages)
        val total = pending.size
        if (total == 0) {
            val doneMsg = if (errors > 0) {
                "No URLs queued ($errors provider error(s)). Check internet or enter a public HTTPS URL manually."
            } else {
                "Queue empty. Add custom RSS feeds, seed queries, or crawl a public HTTPS URL directly."
            }
            val finalState = DiscoveryProgress(
                isRunning = false,
                phase = "Completed",
                processedCount = 0,
                totalCount = 0,
                discoveredPlatforms = 0,
                errorsCount = errors,
                lastMessage = doneMsg
            )
            _progress.value = finalState
            settingsStore.recordDiscoveryTimestamp()
            return finalState
        }

        var processed = 0
        for (item in pending) {
            if (cancelRequested || bytesUsed >= maxBytes) break
            processed++
            _progress.value = DiscoveryProgress(
                isRunning = true,
                phase = "Crawling & analyzing",
                processedCount = processed,
                totalCount = total,
                discoveredPlatforms = discovered,
                errorsCount = errors,
                lastMessage = "Inspecting ${UrlValidator.sanitizeDisplayHost(item.targetUrl)} ($processed/$total)"
            )
            db.discoveryQueueDao().updateStatus(item.id, "RUNNING", null, item.retryCount, System.currentTimeMillis())

            val result = inspectAndIngestUrl(item.targetUrl, item.querySource)
            result.onSuccess { outcome ->
                bytesUsed += outcome.bytesDownloaded
                if (outcome.isNewPlatform) discovered++
                db.discoveryQueueDao().updateStatus(item.id, "COMPLETED", null, item.retryCount, System.currentTimeMillis())
            }.onFailure { err ->
                errors++
                val nextRetries = item.retryCount + 1
                val nextStatus = if (nextRetries >= 3) "FAILED" else "PENDING"
                db.discoveryQueueDao().updateStatus(item.id, nextStatus, err.message, nextRetries, System.currentTimeMillis())
                logEvent(
                    eventType = "CRAWL_ERROR",
                    title = "Extraction skipped: ${UrlValidator.sanitizeDisplayHost(item.targetUrl)}",
                    detail = err.message ?: "Unknown extraction error",
                    sourceUrl = item.targetUrl,
                    isError = true
                )
            }
        }

        // Flag expired / expiring promotions across database
        val now = System.currentTimeMillis()
        db.promotionDao().flagExpired(now)
        db.promotionDao().flagExpiringSoon(now, now + 72L * 3600L * 1000L)

        // Cleanup old completed queue items
        db.discoveryQueueDao().cleanupCompleted(now - 7L * 24L * 3600L * 1000L)
        settingsStore.recordDiscoveryTimestamp(now)

        val finalMsg = if (cancelRequested) {
            "Scan cancelled after $processed/$total URL(s). Progress saved."
        } else {
            "Scan finished: $processed URL(s) analyzed, $discovered new platform(s), $errors error(s)."
        }
        val finalState = DiscoveryProgress(
            isRunning = false,
            phase = if (cancelRequested) "Cancelled" else "Completed",
            processedCount = processed,
            totalCount = total,
            discoveredPlatforms = discovered,
            errorsCount = errors,
            lastMessage = finalMsg
        )
        _progress.value = finalState
        return finalState
    }

    data class IngestOutcome(
        val platformId: String,
        val isNewPlatform: Boolean,
        val bytesDownloaded: Long
    )

    suspend fun inspectAndIngestUrl(rawUrl: String, querySource: String = "Manual URL Audit"): Result<IngestOutcome> {
        val normalized = UrlValidator.normalizeUrl(rawUrl)
            ?: return Result.failure(IllegalArgumentException("Only valid public HTTPS URLs are permitted."))

        if (normalized.endsWith("sitemap.xml", ignoreCase = true)) {
            return extractor.fetchSitemapUrls(normalized, limit = 15).map { urls ->
                urls.forEach { u ->
                    db.discoveryQueueDao().enqueue(
                        DiscoveryQueueEntity(
                            id = UrlValidator.stableId("q", u),
                            targetUrl = u,
                            taskType = DiscoveryTaskType.NEW_DISCOVERY.name,
                            querySource = "Sitemap: $normalized",
                            priority = 1
                        )
                    )
                }
                logEvent(
                    eventType = "SITEMAP_INDEXED",
                    title = "Sitemap discovered (${urls.size} URLs)",
                    detail = "Enqueued ${urls.size} public HTTPS URLs from $normalized",
                    sourceUrl = normalized
                )
                IngestOutcome(UrlValidator.stableId("plat", UrlValidator.extractDomain(normalized)), false, 0L)
            }
        }

        if (normalized.endsWith(".rss", ignoreCase = true) ||
            normalized.endsWith(".xml", ignoreCase = true) && normalized.contains("feed", ignoreCase = true) ||
            normalized.endsWith("/feed", ignoreCase = true)
        ) {
            return extractor.fetchRssFeed(normalized, limit = 10).map { hits ->
                hits.forEach { hit ->
                    db.discoveryQueueDao().enqueue(
                        DiscoveryQueueEntity(
                            id = UrlValidator.stableId("q", hit.url),
                            targetUrl = hit.url,
                            taskType = DiscoveryTaskType.NEW_DISCOVERY.name,
                            querySource = "RSS Feed: $normalized",
                            priority = 2
                        )
                    )
                }
                logEvent(
                    eventType = "RSS_INDEXED",
                    title = "RSS feed indexed (${hits.size} URLs)",
                    detail = "Auto-queued ${hits.size} public HTTPS URLs from $normalized",
                    sourceUrl = normalized
                )
                IngestOutcome(UrlValidator.stableId("plat", UrlValidator.extractDomain(normalized)), false, 0L)
            }
        }

        val extractRes = extractor.crawlAndExtract(normalized)
        return extractRes.map { page ->
            val now = System.currentTimeMillis()
            val settings = settingsStore.getCurrent()
            val existingByDomain = db.platformDao().getByDomain(page.domain)
            val platformId = existingByDomain?.id ?: UrlValidator.stableId("plat", page.domain)
            val isNew = existingByDomain == null

            // Check content change detection via SHA-256 fingerprint
            val contentChanged = existingByDomain?.contentFingerprint != null &&
                existingByDomain.contentFingerprint != page.contentHash

            // Persist source document with change tracking
            db.sourceDocumentDao().upsert(
                SourceDocumentEntity(
                    id = UrlValidator.stableId("doc", page.normalizedUrl),
                    platformId = platformId,
                    url = page.url,
                    normalizedUrl = page.normalizedUrl,
                    documentType = when {
                        page.normalizedUrl.contains("terms", true) || page.normalizedUrl.contains("rules", true) -> "OFFICIAL_TERMS"
                        else -> "WEBPAGE"
                    },
                    title = page.title,
                    excerpt = page.excerpt,
                    contentHash = page.contentHash,
                    httpStatus = page.httpStatus,
                    robotsAllowed = page.robotsAllowed,
                    collectedAt = now,
                    lastChangedAt = if (contentChanged || isNew) now else (existingByDomain.lastUpdatedAt)
                )
            )

            // Update 14 mandatory eligibility rules from documented signals (unknown stays UNKNOWN!)
            val priorRules = db.eligibilityRuleDao().getForPlatformOnce(platformId).associateBy { it.questionNumber }
            val updatedRules = EligibilityEngine.MANDATORY_QUESTIONS.map { (qNum, qText) ->
                val prior = priorRules[qNum]
                val extractedAns: AnswerState = when (qNum) {
                    1 -> page.noDepositSignal
                    2 -> page.noPurchaseSignal
                    3 -> page.freeCreditsSignal
                    4 -> page.redeemablePrizeSignal
                    5 -> page.paidUpgradeSignal
                    6 -> if (page.noPurchaseSignal == AnswerState.YES) AnswerState.NO else AnswerState.UNKNOWN
                    7 -> page.minPlayRequirement
                    10 -> page.kycRequired
                    11 -> if (page.restrictedStateCodes.isNotEmpty()) AnswerState.YES else AnswerState.UNKNOWN
                    12 -> page.ageRestrictionSignal
                    13 -> AnswerState.YES
                    14 -> page.feeOnRedemptionSignal
                    else -> AnswerState.UNKNOWN
                }
                val finalAns = if (extractedAns != AnswerState.UNKNOWN) {
                    extractedAns.name
                } else {
                    prior?.answerState ?: AnswerState.UNKNOWN.name
                }
                val summary = if (extractedAns != AnswerState.UNKNOWN) {
                    "Extracted from public page (${page.domain}) via $querySource."
                } else {
                    prior?.evidenceSummary ?: "Not documented in crawled source; remains UNKNOWN."
                }
                EligibilityRuleEntity(
                    id = UrlValidator.stableId("elig", "$platformId:$qNum"),
                    platformId = platformId,
                    questionNumber = qNum,
                    questionText = qText,
                    answerState = finalAns,
                    evidenceSummary = summary,
                    sourceUrl = if (extractedAns != AnswerState.UNKNOWN) page.normalizedUrl else prior?.sourceUrl,
                    updatedAt = now
                )
            }

            // Ensure base platform exists before child inserts (FK constraints!)
            val brandName = existingByDomain?.brandName ?: deriveBrandName(page.title, page.domain)
            val basePlatform = (existingByDomain ?: PlatformEntity(
                id = platformId,
                brandName = brandName,
                officialWebsite = "https://${page.domain}",
                canonicalDomain = page.domain,
                firstDiscoveredAt = now
            )).copy(
                gameCategoriesCsv = page.detectedCategories.joinToString(",") { it.name }
                    .ifEmpty { existingByDomain?.gameCategoriesCsv.orEmpty() },
                minCashoutUsd = page.minCashoutUsd ?: existingByDomain?.minCashoutUsd,
                publishedProcessingEstimate = page.publishedProcessingEstimate ?: existingByDomain?.publishedProcessingEstimate,
                withdrawalFeesInfo = page.withdrawalFeesInfo ?: existingByDomain?.withdrawalFeesInfo,
                kycRequired = if (page.kycRequired != AnswerState.UNKNOWN) page.kycRequired.name else existingByDomain?.kycRequired ?: "UNKNOWN",
                playthroughRequirement = page.playthroughSummary ?: existingByDomain?.playthroughRequirement,
                freeEntryMethodsSummary = page.freeEntryMethodsSummary ?: existingByDomain?.freeEntryMethodsSummary,
                mailInEntryAvailable = if (page.mailInEntryAvailable != AnswerState.UNKNOWN) page.mailInEntryAvailable.name else existingByDomain?.mailInEntryAvailable ?: "UNKNOWN",
                dailyCreditsSummary = page.dailyCreditsSummary ?: existingByDomain?.dailyCreditsSummary,
                termsUrl = page.termsUrl ?: existingByDomain?.termsUrl,
                sweepstakesRulesUrl = page.sweepstakesRulesUrl ?: existingByDomain?.sweepstakesRulesUrl,
                publishedRtpRange = page.publishedRtpRange ?: existingByDomain?.publishedRtpRange,
                winningOddsNote = if (page.publishedRtpRange != null) {
                    "Published theoretical RTP reference: ${page.publishedRtpRange}. RTP is a long-run statistical measure and never predicts an individual outcome."
                } else {
                    existingByDomain?.winningOddsNote ?: "Unavailable — no verified official game mathematics published."
                },
                contentFingerprint = page.contentHash,
                hasActivePromo = !page.dailyCreditsSummary.isNullOrBlank() || page.freeCreditsSignal == AnswerState.YES || (existingByDomain?.hasActivePromo == true),
                promoStatus = if (!page.dailyCreditsSummary.isNullOrBlank()) "ACTIVE_REPORTED" else existingByDomain?.promoStatus ?: "UNVERIFIED",
                lastVerifiedAt = now,
                lastUpdatedAt = now
            )

            db.platformDao().upsert(basePlatform)
            db.eligibilityRuleDao().upsertAll(updatedRules)

            // Save geographic restrictions
            if (page.restrictedStateCodes.isNotEmpty()) {
                val geoEntities = page.restrictedStateCodes.mapNotNull { code ->
                    val info = GeographyEngine.findState(code) ?: return@mapNotNull null
                    GeographicRestrictionEntity(
                        id = UrlValidator.stableId("geo", "$platformId:${info.code}"),
                        platformId = platformId,
                        stateCode = info.code,
                        stateName = info.name,
                        participationStatus = GeoStatus.RESTRICTED.name,
                        promoEntryStatus = GeoStatus.RESTRICTED.name,
                        redemptionStatus = GeoStatus.RESTRICTED.name,
                        legalUncertaintyNote = info.commonlyRestrictedNote,
                        sourceUrl = page.normalizedUrl,
                        updatedAt = now
                    )
                }
                db.geographicRestrictionDao().upsertAll(geoEntities)
            }

            // Record promotional offer if detected
            if (!page.dailyCreditsSummary.isNullOrBlank()) {
                db.promotionDao().upsert(
                    PromotionEntity(
                        id = UrlValidator.stableId("promo", "$platformId:${page.dailyCreditsSummary.lowercase(Locale.US)}"),
                        platformId = platformId,
                        title = "Daily Free Credits / Bonus Mention",
                        description = page.dailyCreditsSummary,
                        promotionType = PromotionType.DAILY_FREE_CREDITS.name,
                        freeEntryMethod = page.freeEntryMethodsSummary ?: "Free daily claim (verify official terms)",
                        redemptionEligible = page.redeemablePrizeSignal.name,
                        sourceUrl = page.normalizedUrl,
                        lastConfirmedActiveAt = now,
                        firstSeenAt = now
                    )
                )
            }

            // Record official policy evidence if terms/rules/cashout extracted
            if (page.minCashoutUsd != null || page.termsUrl != null || page.noPurchaseSignal == AnswerState.YES) {
                val evSummary = buildString {
                    if (page.noPurchaseSignal == AnswerState.YES) append("No purchase necessary clause detected. ")
                    if (page.minCashoutUsd != null) append("Minimum redemption referenced: $${page.minCashoutUsd}. ")
                    if (page.publishedProcessingEstimate != null) append("Published processing estimate: ${page.publishedProcessingEstimate}. ")
                    if (page.mailInEntryAvailable == AnswerState.YES) append("Mail-in/AMOE option referenced.")
                }.trim().ifEmpty { "Public policy metadata extracted." }

                val fp = PayoutIntelligenceEngine.buildEvidenceFingerprint(platformId, page.normalizedUrl, evSummary)
                db.payoutEvidenceDao().upsert(
                    PayoutEvidenceEntity(
                        id = UrlValidator.stableId("ev", fp),
                        platformId = platformId,
                        title = "Extracted Policy & Terms Signal",
                        summary = evSummary,
                        sourceUrl = page.normalizedUrl,
                        evidenceClassification = EvidenceClassification.OFFICIAL_DOCUMENTATION.name,
                        evidenceCategory = EvidenceCategory.OFFICIAL_POLICY.name,
                        verificationStatus = VerificationStatus.PARTIALLY_VERIFIED.name,
                        confidenceLevel = 0.65,
                        isPositive = null,
                        collectedAt = now,
                        fingerprintHash = fp
                    )
                )
            }

            // Re-evaluate eligibility, payout intelligence, and ranking score
            val rescored = rescorePlatform(platformId, settings.userStateCode, "Crawl extraction via $querySource")

            // Alert on significant changes
            if (isNew) {
                emitAlert(
                    platformId = platformId,
                    type = AlertType.NEW_PLATFORM,
                    title = "Discovered: $brandName",
                    message = "Added from $querySource as Class ${rescored.eligibilityClass.removePrefix("CLASS_")}. Verify terms before relying on promotions.",
                    sourceUrl = page.normalizedUrl
                )
                logEvent(
                    platformId = platformId,
                    platformName = brandName,
                    eventType = "PLATFORM_DISCOVERED",
                    title = "New platform discovered: $brandName",
                    detail = "Source: $querySource • ${rescored.eligibilityReason}",
                    sourceUrl = page.normalizedUrl
                )
            } else if (contentChanged) {
                emitAlert(
                    platformId = platformId,
                    type = AlertType.POLICY_CHANGED,
                    title = "Content changed: $brandName",
                    message = "SHA-256 fingerprint changed on ${page.domain}. Re-audit terms and redemption conditions.",
                    sourceUrl = page.normalizedUrl
                )
                logEvent(
                    platformId = platformId,
                    platformName = brandName,
                    eventType = "CONTENT_CHANGED",
                    title = "Page fingerprint changed: $brandName",
                    detail = "Detected updated text on ${page.normalizedUrl}",
                    sourceUrl = page.normalizedUrl
                )
            }

            if (existingByDomain?.minCashoutUsd != null && page.minCashoutUsd != null &&
                existingByDomain.minCashoutUsd != page.minCashoutUsd
            ) {
                emitAlert(
                    platformId = platformId,
                    type = AlertType.THRESHOLD_CHANGED,
                    title = "Cashout threshold changed: $brandName",
                    message = "Updated from $${existingByDomain.minCashoutUsd} to $${page.minCashoutUsd}.",
                    sourceUrl = page.normalizedUrl
                )
            }

            // Queue discovered terms & sweepstakes rules pages if not yet inspected
            listOfNotNull(page.termsUrl, page.sweepstakesRulesUrl).distinct().forEach { ruleUrl ->
                db.discoveryQueueDao().enqueue(
                    DiscoveryQueueEntity(
                        id = UrlValidator.stableId("q", ruleUrl),
                        targetUrl = ruleUrl,
                        taskType = DiscoveryTaskType.TERMS_REDEMPTION.name,
                        querySource = "Terms link from ${page.domain}",
                        priority = 5
                    )
                )
            }

            // Autonomous outbound link discovery from directories, reviews, and community posts
            if (settings.outboundDiscoveryEnabled) {
                val relevanceTerms = listOf("sweep", "slot", "casino", "prize", "redeem", "terms", "rules", "amoe", "bonus")
                val discoveredOutbound = page.outboundUrls.filter { link ->
                    val lower = link.lowercase(Locale.US)
                    relevanceTerms.any { lower.contains(it) } &&
                        !lower.contains("facebook.com") &&
                        !lower.contains("twitter.com") &&
                        !lower.contains("x.com") &&
                        !lower.contains("instagram.com") &&
                        !lower.contains("youtube.com") &&
                        !lower.contains("tiktok.com") &&
                        !lower.contains("linkedin.com")
                }.take(5)

                discoveredOutbound.forEach { link ->
                    db.discoveryQueueDao().enqueue(
                        DiscoveryQueueEntity(
                            id = UrlValidator.stableId("q", link),
                            targetUrl = link,
                            taskType = DiscoveryTaskType.NEW_DISCOVERY.name,
                            querySource = "Outbound link from ${page.domain}",
                            priority = 2
                        )
                    )
                }
            }

            IngestOutcome(platformId, isNew, page.bytesDownloaded)
        }
    }

    suspend fun requeueFailed() {
        db.discoveryQueueDao().requeueFailed()
    }

    suspend fun clearCompleted() {
        db.discoveryQueueDao().clearCompleted()
    }

    suspend fun rescorePlatform(platformId: String, userStateCode: String, reason: String): PlatformEntity {
        val current = db.platformDao().getById(platformId)
            ?: error("Platform $platformId not found")
        val settings = settingsStore.getCurrent()
        val rules = db.eligibilityRuleDao().getForPlatformOnce(platformId)
        val evidence = db.payoutEvidenceDao().getForPlatformOnce(platformId)
        val reports = db.consumerReportDao().getForPlatformOnce(platformId)
        val geos = db.geographicRestrictionDao().getForPlatformOnce(platformId)
        val promos = db.promotionDao().getAllOnce().filter { it.platformId == platformId && !it.isExpired }

        val eligEval = EligibilityEngine.evaluate(
            rules = rules,
            isPlatformActive = current.isActive,
            allPromosExpired = false
        )

        val payoutEval = PayoutIntelligenceEngine.evaluate(
            platform = current,
            rawEvidence = evidence,
            reports = reports
        )

        val restrictedCodes = geos.filter { it.participationStatus == GeoStatus.RESTRICTED.name }
            .map { it.stateCode }.toSet()
        val userGeoStatus = GeographyEngine.evaluateStateStatus(
            explicitRestrictedCodes = restrictedCodes,
            targetStateCode = userStateCode,
            hasTermsSource = !current.termsUrl.isNullOrBlank() || rules.any { it.answerState != AnswerState.UNKNOWN.name }
        )

        val scoreEval = RankingEngine.computeScore(
            platform = current.copy(eligibilityClass = eligEval.eligibilityClass.name),
            freeEntryScore = eligEval.freeEntryAccessibilityScore,
            payoutReliabilityScore = payoutEval.reliabilityScore,
            evidenceConfidence = payoutEval.evidenceConfidence,
            termsTransparencyScore = eligEval.termsTransparencyScore,
            userGeoStatus = userGeoStatus,
            activePromoCount = promos.size,
            weights = settings.rankingWeights
        )

        val verificationStatus = when {
            !current.isActive -> VerificationStatus.EXPIRED
            payoutEval.evidenceConfidence >= 65.0 && eligEval.answeredCount >= 8 -> VerificationStatus.VERIFIED
            eligEval.answeredCount >= 3 || payoutEval.evidenceConfidence >= 25.0 -> VerificationStatus.PARTIALLY_VERIFIED
            else -> VerificationStatus.UNDER_INVESTIGATION
        }

        val now = System.currentTimeMillis()
        val updated = current.copy(
            eligibilityClass = eligEval.eligibilityClass.name,
            eligibilityReason = eligEval.reason,
            verificationStatus = verificationStatus.name,
            previousOverallScore = current.overallScore.takeIf { it != scoreEval.overallScore },
            overallScore = scoreEval.overallScore,
            payoutReliabilityScore = payoutEval.reliabilityScore,
            evidenceConfidence = payoutEval.evidenceConfidence,
            freeEntryAccessibilityScore = eligEval.freeEntryAccessibilityScore,
            redemptionAccessibilityScore = scoreEval.redemptionAccessibilityScore,
            promoValueScore = scoreEval.promoValueScore,
            geoEligibilityScore = scoreEval.geoEligibilityScore,
            termsTransparencyScore = eligEval.termsTransparencyScore,
            lastUpdatedAt = now
        )
        db.platformDao().upsert(updated)

        // Append reproducible score snapshot
        db.scoreSnapshotDao().upsert(
            ScoreSnapshotEntity(
                id = UrlValidator.stableId("snap", "$platformId:$now"),
                platformId = platformId,
                overallScore = scoreEval.overallScore,
                payoutReliabilityScore = payoutEval.reliabilityScore,
                evidenceConfidence = payoutEval.evidenceConfidence,
                freeEntryAccessibilityScore = eligEval.freeEntryAccessibilityScore,
                redemptionAccessibilityScore = scoreEval.redemptionAccessibilityScore,
                promoValueScore = scoreEval.promoValueScore,
                geoEligibilityScore = scoreEval.geoEligibilityScore,
                termsTransparencyScore = eligEval.termsTransparencyScore,
                eligibilityClass = eligEval.eligibilityClass.name,
                methodologyWeightsJson = settings.rankingWeights.normalized().toJson(),
                minCashoutUsd = updated.minCashoutUsd,
                capturedAt = now
            )
        )

        if (current.verificationStatus != verificationStatus.name) {
            db.verificationRecordDao().upsert(
                VerificationRecordEntity(
                    id = UrlValidator.stableId("ver", "$platformId:$now"),
                    platformId = platformId,
                    verificationType = "AUTOMATED_REEVAL",
                    previousStatus = current.verificationStatus,
                    newStatus = verificationStatus.name,
                    notes = "$reason • ${eligEval.reason}",
                    sourceUrl = current.termsUrl ?: current.officialWebsite,
                    verifiedAt = now
                )
            )
        }

        if (current.eligibilityClass in setOf("CLASS_A", "CLASS_B") &&
            !eligEval.eligibilityClass.qualifiesForPrimaryRanking
        ) {
            emitAlert(
                platformId = platformId,
                type = AlertType.DISQUALIFIED,
                title = "Disqualified: ${updated.brandName}",
                message = "Reclassified to Class ${eligEval.eligibilityClass.code}: ${eligEval.reason}",
                sourceUrl = updated.termsUrl ?: updated.officialWebsite
            )
        }

        return updated
    }

    suspend fun emitAlert(
        platformId: String?,
        type: AlertType,
        title: String,
        message: String,
        sourceUrl: String?
    ) {
        val settings = settingsStore.getCurrent()
        if (type.name !in settings.enabledAlertTypes) return
        val alert = UserAlertEntity(
            id = UrlValidator.stableId("alrt", "$platformId:${type.name}:${title}:${System.currentTimeMillis() / 60000}"),
            platformId = platformId,
            alertType = type.name,
            title = title,
            message = message,
            sourceUrl = sourceUrl,
            isRead = false,
            createdAt = System.currentTimeMillis()
        )
        db.userAlertDao().insert(alert)
        notificationHelper.showAlert(title, message, alert.id.hashCode())
    }

    suspend fun logEvent(
        platformId: String? = null,
        platformName: String? = null,
        eventType: String,
        title: String,
        detail: String,
        sourceUrl: String? = null,
        isError: Boolean = false
    ) {
        db.discoveryEventDao().insert(
            DiscoveryEventEntity(
                id = UrlValidator.stableId("evt", "$eventType:$title:${System.nanoTime()}"),
                platformId = platformId,
                platformName = platformName,
                eventType = eventType,
                title = title,
                detail = detail,
                sourceUrl = sourceUrl,
                isError = isError,
                occurredAt = System.currentTimeMillis()
            )
        )
    }

    private fun deriveBrandName(title: String, domain: String): String {
        val domainBase = domain.substringBefore(".")
            .replace("-", " ")
            .split(" ")
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase(Locale.US) } }
        val titleLead = title.substringBefore(" - ")
            .substringBefore(" | ")
            .substringBefore(" : ")
            .trim()
        return if (titleLead.length in 3..34 && !titleLead.contains("http", true)) {
            titleLead
        } else {
            domainBase
        }
    }
}
