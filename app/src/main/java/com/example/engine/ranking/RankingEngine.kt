package com.example.engine.ranking

import com.example.core.model.EligibilityClass
import com.example.core.model.GeoStatus
import com.example.core.model.RankingCategory
import com.example.data.database.PlatformEntity
import com.example.data.preferences.RankingWeights

data class OpportunityScoreResult(
    val overallScore: Double,
    val freeParticipationScore: Double,
    val payoutReliabilityScore: Double,
    val redemptionAccessibilityScore: Double,
    val promoValueScore: Double,
    val geoEligibilityScore: Double,
    val evidenceQualityScore: Double,
    val termsTransparencyScore: Double,
    val antiHypeCapApplied: Boolean
)

object RankingEngine {

    /**
     * Computes a transparent opportunity score using configurable [weights].
     * Anti-hype invariant: High promotional value CANNOT compensate for an unverified cashout system.
     */
    fun computeScore(
        platform: PlatformEntity,
        freeEntryScore: Double,
        payoutReliabilityScore: Double,
        evidenceConfidence: Double,
        termsTransparencyScore: Double,
        userGeoStatus: GeoStatus,
        activePromoCount: Int,
        weights: RankingWeights
    ): OpportunityScoreResult {
        val w = weights.normalized()

        val redemptionAccess = calculateRedemptionAccessibility(
            minCashoutUsd = platform.minCashoutUsd,
            hasFees = platform.withdrawalFeesInfo?.contains("fee", ignoreCase = true) == true &&
                platform.withdrawalFeesInfo.contains("no fee", ignoreCase = true).not() &&
                platform.withdrawalFeesInfo.contains("none", ignoreCase = true).not(),
            kycRequired = platform.kycRequired,
            hasPublishedProcessing = !platform.publishedProcessingEstimate.isNullOrBlank()
        )

        val promoValue = when {
            activePromoCount <= 0 && !platform.hasActivePromo -> 15.0
            activePromoCount >= 3 -> 90.0
            activePromoCount == 2 -> 75.0
            else -> 60.0
        }

        val geoScore = when (userGeoStatus) {
            GeoStatus.PERMITTED -> 100.0
            GeoStatus.ENTRY_ONLY -> 35.0
            GeoStatus.UNCERTAIN -> 45.0
            GeoStatus.UNKNOWN -> 50.0
            GeoStatus.RESTRICTED -> 0.0
        }

        val rawComposite =
            (freeEntryScore * w.freeParticipation) +
                (payoutReliabilityScore * w.payoutReliability) +
                (redemptionAccess * w.redemptionAccessibility) +
                (promoValue * w.promoValue) +
                (geoScore * w.geoEligibility) +
                (evidenceConfidence * w.evidenceQuality) +
                (termsTransparencyScore * w.termsTransparency)

        // Anti-hype cap: prevent promotional claims from elevating unverified or non-qualifying platforms
        val eClass = EligibilityClass.fromName(platform.eligibilityClass)
        val capApplied = evidenceConfidence < 25.0 && rawComposite > 55.0
        var finalScore = if (capApplied) 55.0 else rawComposite

        if (!eClass.qualifiesForPrimaryRanking) {
            finalScore = finalScore.coerceAtMost(
                when (eClass) {
                    EligibilityClass.CLASS_E -> 52.0
                    EligibilityClass.CLASS_C -> 38.0
                    EligibilityClass.CLASS_D -> 22.0
                    EligibilityClass.CLASS_F -> 10.0
                    else -> 55.0
                }
            )
        }

        return OpportunityScoreResult(
            overallScore = finalScore.coerceIn(0.0, 100.0),
            freeParticipationScore = freeEntryScore.coerceIn(0.0, 100.0),
            payoutReliabilityScore = payoutReliabilityScore.coerceIn(0.0, 100.0),
            redemptionAccessibilityScore = redemptionAccess.coerceIn(0.0, 100.0),
            promoValueScore = promoValue.coerceIn(0.0, 100.0),
            geoEligibilityScore = geoScore.coerceIn(0.0, 100.0),
            evidenceQualityScore = evidenceConfidence.coerceIn(0.0, 100.0),
            termsTransparencyScore = termsTransparencyScore.coerceIn(0.0, 100.0),
            antiHypeCapApplied = capApplied
        )
    }

    fun calculateRedemptionAccessibility(
        minCashoutUsd: Double?,
        hasFees: Boolean,
        kycRequired: String,
        hasPublishedProcessing: Boolean
    ): Double {
        if (minCashoutUsd == null) return 20.0
        val thresholdScore = when {
            minCashoutUsd <= 10.0 -> 95.0
            minCashoutUsd <= 25.0 -> 85.0
            minCashoutUsd <= 50.0 -> 70.0
            minCashoutUsd <= 100.0 -> 50.0
            else -> 30.0
        }
        val feePenalty = if (hasFees) 15.0 else 0.0
        val kycNote = if (kycRequired == "YES") 5.0 else 0.0 // standard compliance, minor friction
        val processingBonus = if (hasPublishedProcessing) 5.0 else 0.0
        return (thresholdScore - feePenalty - kycNote + processingBonus).coerceIn(0.0, 100.0)
    }

    fun sortForCategory(
        platforms: List<PlatformEntity>,
        category: RankingCategory
    ): List<PlatformEntity> {
        return when (category) {
            RankingCategory.OVERALL ->
                platforms.sortedWith(compareByDescending<PlatformEntity> { it.overallScore }.thenByDescending { it.evidenceConfidence })
            RankingCategory.PAYOUT_REPUTATION ->
                platforms.sortedWith(compareByDescending<PlatformEntity> { it.payoutReliabilityScore }.thenByDescending { it.evidenceConfidence })
            RankingCategory.LOWEST_CASHOUT ->
                platforms.sortedWith(compareBy(nullsLast()) { it.minCashoutUsd })
            RankingCategory.DAILY_CREDITS ->
                platforms.sortedWith(
                    compareByDescending<PlatformEntity> { !it.dailyCreditsSummary.isNullOrBlank() }
                        .thenByDescending { it.overallScore }
                )
            RankingCategory.PROMO_ENTRIES ->
                platforms.sortedWith(
                    compareByDescending<PlatformEntity> { it.hasActivePromo }
                        .thenByDescending { it.promoValueScore }
                )
            RankingCategory.REDEMPTION_TRANSPARENCY ->
                platforms.sortedWith(compareByDescending<PlatformEntity> { it.termsTransparencyScore }.thenByDescending { it.payoutReliabilityScore })
            RankingCategory.REDEMPTION_ACCESSIBILITY ->
                platforms.sortedWith(compareByDescending<PlatformEntity> { it.redemptionAccessibilityScore }.thenBy(nullsLast()) { it.minCashoutUsd })
            RankingCategory.GEO_ACCESSIBILITY ->
                platforms.sortedWith(compareByDescending<PlatformEntity> { it.geoEligibilityScore }.thenByDescending { it.overallScore })
            RankingCategory.NEW_DISCOVERIES ->
                platforms.sortedByDescending { it.firstDiscoveredAt }
            RankingCategory.RECENTLY_IMPROVED ->
                platforms.sortedByDescending { it.overallScore - (it.previousOverallScore ?: it.overallScore) }
        }
    }
}
