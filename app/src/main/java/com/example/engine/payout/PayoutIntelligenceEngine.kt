package com.example.engine.payout

import com.example.core.model.EvidenceCategory
import com.example.core.model.EvidenceClassification
import com.example.core.security.UrlValidator
import com.example.data.database.ConsumerReportEntity
import com.example.data.database.PayoutEvidenceEntity
import com.example.data.database.PlatformEntity
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class PayoutIntelligenceResult(
    val reliabilityScore: Double,
    val evidenceConfidence: Double,
    val corroboratedWithdrawalCount: Int,
    val unresolvedComplaintCount: Int,
    val policyTransparencyComponent: Double?,
    val consistencyComponent: Double?,
    val complaintComponent: Double?,
    val regulatoryComponent: Double?,
    val processingTransparencyComponent: Double?,
    val recencyComponent: Double?,
    val explanation: String
)

/**
 * Evaluates platform payment credibility independently of gameplay winning probability.
 *
 * Weights (Section 6.3):
 * - Independently corroborated successful redemptions: 30%
 * - Redemption policy transparency: 15%
 * - Consistency of redemption experiences: 15%
 * - Consumer complaint patterns: 15%
 * - Regulatory & operational transparency: 10%
 * - Redemption processing transparency: 10%
 * - Evidence recency: 5%
 *
 * Missing evidence lowers [evidenceConfidence], NEVER becoming an artificial negative score.
 */
object PayoutIntelligenceEngine {

    private const val W_CORROBORATED = 0.30
    private const val W_POLICY = 0.15
    private const val W_CONSISTENCY = 0.15
    private const val W_COMPLAINTS = 0.15
    private const val W_REGULATORY = 0.10
    private const val W_PROCESSING = 0.10
    private const val W_RECENCY = 0.05

    fun buildEvidenceFingerprint(platformId: String, sourceUrl: String, summary: String): String {
        val domain = UrlValidator.extractDomain(sourceUrl)
        val normalizedSnippet = summary.lowercase().replace(Regex("\\s+"), " ").trim().take(180)
        return UrlValidator.sha256("$platformId|$domain|$normalizedSnippet")
    }

    fun deduplicateSyndicated(evidenceList: List<PayoutEvidenceEntity>): List<PayoutEvidenceEntity> {
        val seenFingerprints = mutableSetOf<String>()
        val seenDomainTitle = mutableSetOf<String>()
        return evidenceList.sortedByDescending {
            EvidenceClassification.fromName(it.evidenceClassification).baseWeight
        }.map { item ->
            val domain = UrlValidator.extractDomain(item.sourceUrl)
            val normTitle = item.title.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim().take(60)
            val key = "$domain|$normTitle"
            val isDup = !seenFingerprints.add(item.fingerprintHash) || !seenDomainTitle.add(key)
            item.copy(isSyndicatedDuplicate = isDup)
        }
    }

    fun evaluate(
        platform: PlatformEntity,
        rawEvidence: List<PayoutEvidenceEntity>,
        reports: List<ConsumerReportEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): PayoutIntelligenceResult {
        val deduped = deduplicateSyndicated(rawEvidence).filter { !it.isSyndicatedDuplicate }

        val successfulIndependent = deduped.filter { ev ->
            val cat = EvidenceCategory.fromName(ev.evidenceCategory)
            val cls = EvidenceClassification.fromName(ev.evidenceClassification)
            cat == EvidenceCategory.SUCCESSFUL_WITHDRAWAL &&
                ev.isPositive == true &&
                cls in setOf(
                    EvidenceClassification.INDEPENDENT_VERIFIED,
                    EvidenceClassification.INDEPENDENT_REPORTED
                )
        }

        val distinctDomainsForSuccess = successfulIndependent
            .map { UrlValidator.extractDomain(it.sourceUrl) }
            .toSet()

        val withdrawalIssues = deduped.filter { ev ->
            val cat = EvidenceCategory.fromName(ev.evidenceCategory)
            cat in setOf(
                EvidenceCategory.REJECTED_WITHDRAWAL,
                EvidenceCategory.WITHDRAWAL_DELAY,
                EvidenceCategory.ACCOUNT_CLOSURE
            ) || ev.isPositive == false
        }

        val regulatoryIssues = deduped.filter { ev ->
            EvidenceCategory.fromName(ev.evidenceCategory) == EvidenceCategory.REGULATORY_ACTION
        }

        val unresolvedReports = reports.filter { !it.isResolved }

        // 1. Independently corroborated successful redemptions (30%)
        val corroboratedComponent: Double? = when {
            successfulIndependent.isEmpty() -> null
            distinctDomainsForSuccess.size >= 3 -> 95.0
            distinctDomainsForSuccess.size == 2 -> 82.0
            else -> 64.0
        }

        // 2. Redemption policy transparency (15%)
        val policyFieldsPresent = listOf(
            platform.minCashoutUsd != null,
            !platform.termsUrl.isNullOrBlank(),
            !platform.withdrawalFeesInfo.isNullOrBlank(),
            platform.kycRequired != "UNKNOWN",
            !platform.playthroughRequirement.isNullOrBlank()
        ).count { it }
        val policyComponent: Double? = if (policyFieldsPresent == 0) {
            null
        } else {
            (policyFieldsPresent / 5.0) * 100.0
        }

        // 3. Consistency of redemption experiences (15%)
        val experienceTotal = successfulIndependent.size + withdrawalIssues.size
        val consistencyComponent: Double? = if (experienceTotal == 0) {
            null
        } else {
            val posWeight = successfulIndependent.sumOf {
                EvidenceClassification.fromName(it.evidenceClassification).baseWeight
            }
            val negWeight = withdrawalIssues.sumOf {
                EvidenceClassification.fromName(it.evidenceClassification).baseWeight
            }
            val totalWeight = (posWeight + negWeight).coerceAtLeast(0.01)
            (posWeight / totalWeight) * 100.0
        }

        // 4. Consumer complaint patterns (15%)
        val complaintComponent: Double? = if (reports.isEmpty() && withdrawalIssues.isEmpty()) {
            null
        } else {
            val highSeverity = unresolvedReports.count { it.severity.equals("HIGH", ignoreCase = true) }
            val medSeverity = unresolvedReports.count { it.severity.equals("MEDIUM", ignoreCase = true) }
            val penalty = (highSeverity * 22.0) + (medSeverity * 10.0) + (withdrawalIssues.size * 8.0)
            (100.0 - penalty).coerceIn(5.0, 100.0)
        }

        // 5. Regulatory and operational transparency (10%)
        val opFieldsPresent = listOf(
            !platform.operatingCompany.isNullOrBlank(),
            !platform.countryOfOperation.isNullOrBlank(),
            !platform.ownershipInfo.isNullOrBlank(),
            !platform.sweepstakesRulesUrl.isNullOrBlank()
        ).count { it }
        val regulatoryComponent: Double? = if (opFieldsPresent == 0 && regulatoryIssues.isEmpty()) {
            null
        } else {
            val base = (opFieldsPresent / 4.0) * 90.0 + 10.0
            val penalty = regulatoryIssues.size * 30.0
            (base - penalty).coerceIn(0.0, 100.0)
        }

        // 6. Redemption processing transparency (10%)
        val hasPublishedProcessing = !platform.publishedProcessingEstimate.isNullOrBlank()
        val hasConfirmedProcessing = !platform.confirmedProcessingSummary.isNullOrBlank() ||
            deduped.any { it.processingDaysReported != null }
        val processingComponent: Double? = when {
            hasPublishedProcessing && hasConfirmedProcessing -> 95.0
            hasConfirmedProcessing -> 80.0
            hasPublishedProcessing -> 60.0
            else -> null
        }

        // 7. Evidence recency (5%)
        val latestEvidenceTs = (deduped.map { it.publishedAt ?: it.collectedAt } +
            reports.map { it.reportedAt ?: it.collectedAt }).maxOrNull()
        val recencyComponent: Double? = latestEvidenceTs?.let { ts ->
            val ageDays = TimeUnit.MILLISECONDS.toDays(abs(nowMs - ts))
            when {
                ageDays <= 30 -> 100.0
                ageDays <= 90 -> 80.0
                ageDays <= 180 -> 60.0
                ageDays <= 365 -> 35.0
                else -> 15.0
            }
        }

        // Normalize reliability across available components ONLY
        val weightedPairs = listOfNotNull(
            corroboratedComponent?.let { it to W_CORROBORATED },
            policyComponent?.let { it to W_POLICY },
            consistencyComponent?.let { it to W_CONSISTENCY },
            complaintComponent?.let { it to W_COMPLAINTS },
            regulatoryComponent?.let { it to W_REGULATORY },
            processingComponent?.let { it to W_PROCESSING },
            recencyComponent?.let { it to W_RECENCY }
        )

        val availableWeightSum = weightedPairs.sumOf { it.second }
        val reliabilityScore = if (availableWeightSum <= 0.0) {
            0.0
        } else {
            weightedPairs.sumOf { it.first * it.second } / availableWeightSum
        }

        // Evidence confidence reflects coverage + independent corroboration diversity
        val diversityBoost = when {
            distinctDomainsForSuccess.size >= 3 -> 0.25
            distinctDomainsForSuccess.size == 2 -> 0.15
            distinctDomainsForSuccess.size == 1 -> 0.08
            else -> 0.0
        }
        val confidence = ((availableWeightSum * 0.75) + diversityBoost).coerceIn(0.0, 1.0) * 100.0

        val explanation = when {
            availableWeightSum <= 0.0 ->
                "No documented payout evidence collected yet. Missing evidence lowers confidence rather than implying non-payment."
            successfulIndependent.isEmpty() ->
                "Policy metadata available, but zero independently corroborated withdrawals are documented yet."
            else ->
                "${successfulIndependent.size} independent withdrawal report(s) across ${distinctDomainsForSuccess.size} distinct source domain(s); ${unresolvedReports.size} unresolved complaint(s)."
        }

        return PayoutIntelligenceResult(
            reliabilityScore = reliabilityScore.coerceIn(0.0, 100.0),
            evidenceConfidence = confidence.coerceIn(0.0, 100.0),
            corroboratedWithdrawalCount = successfulIndependent.size,
            unresolvedComplaintCount = unresolvedReports.size,
            policyTransparencyComponent = policyComponent,
            consistencyComponent = consistencyComponent,
            complaintComponent = complaintComponent,
            regulatoryComponent = regulatoryComponent,
            processingTransparencyComponent = processingComponent,
            recencyComponent = recencyComponent,
            explanation = explanation
        )
    }
}
