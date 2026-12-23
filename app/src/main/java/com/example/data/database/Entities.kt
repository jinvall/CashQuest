package com.example.data.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "platforms",
    indices = [
        Index(value = ["canonicalDomain"], unique = true),
        Index(value = ["eligibilityClass"]),
        Index(value = ["overallScore"]),
        Index(value = ["payoutReliabilityScore"])
    ]
)
data class PlatformEntity(
    @PrimaryKey val id: String,
    val brandName: String,
    val officialWebsite: String,
    val canonicalDomain: String,
    val duplicateOfPlatformId: String? = null,
    val ownershipInfo: String? = null,
    val operatingCompany: String? = null,
    val countryOfOperation: String? = null,
    val launchDate: String? = null,
    val gameCategoriesCsv: String = "",
    val eligibilityClass: String = "CLASS_E",
    val eligibilityReason: String = "Insufficient verified evidence.",
    val verificationStatus: String = "UNVERIFIED",
    val overallScore: Double = 0.0,
    val previousOverallScore: Double? = null,
    val payoutReliabilityScore: Double = 0.0,
    val evidenceConfidence: Double = 0.0,
    val freeEntryAccessibilityScore: Double = 0.0,
    val redemptionAccessibilityScore: Double = 0.0,
    val promoValueScore: Double = 0.0,
    val geoEligibilityScore: Double = 0.0,
    val termsTransparencyScore: Double = 0.0,
    val minCashoutUsd: Double? = null,
    val publishedProcessingEstimate: String? = null,
    val confirmedProcessingSummary: String? = null,
    val withdrawalFeesInfo: String? = null,
    val kycRequired: String = "UNKNOWN",
    val playthroughRequirement: String? = null,
    val redemptionLimitations: String? = null,
    val freeEntryMethodsSummary: String? = null,
    val mailInEntryAvailable: String = "UNKNOWN",
    val dailyCreditsSummary: String? = null,
    val promoStatus: String = "UNVERIFIED",
    val termsUrl: String? = null,
    val sweepstakesRulesUrl: String? = null,
    val winningOddsNote: String = "Unavailable — no verified official game mathematics published.",
    val publishedRtpRange: String? = null,
    val contentFingerprint: String? = null,
    val hasActivePromo: Boolean = false,
    val isActive: Boolean = true,
    val firstDiscoveredAt: Long = System.currentTimeMillis(),
    val lastVerifiedAt: Long? = null,
    val lastUpdatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "games",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId"), Index("category")]
)
data class GameEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val title: String,
    val category: String,
    val freeParticipation: Boolean = false,
    val cashPrizeEligible: String = "UNKNOWN",
    val publishedRtpPercent: Double? = null,
    val publishedOdds: String? = null,
    val volatility: String? = null,
    val prizeDistribution: String? = null,
    val rulesUrl: String? = null,
    val sourceUrl: String? = null,
    val collectedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "promotions",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId"), Index("isExpired")]
)
data class PromotionEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val title: String,
    val description: String,
    val promotionType: String,
    val freeEntryMethod: String,
    val redemptionEligible: String = "UNKNOWN",
    val restrictions: String? = null,
    val startDate: Long? = null,
    val expirationDate: Long? = null,
    val isExpired: Boolean = false,
    val isExpiringSoon: Boolean = false,
    val sourceUrl: String,
    val lastConfirmedActiveAt: Long = System.currentTimeMillis(),
    val firstSeenAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "eligibility_rules",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["platformId", "questionNumber"], unique = true)]
)
data class EligibilityRuleEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val questionNumber: Int,
    val questionText: String,
    val answerState: String = "UNKNOWN",
    val evidenceSummary: String = "No documented evidence collected yet.",
    val sourceUrl: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "geographic_restrictions",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["platformId", "stateCode"], unique = true)]
)
data class GeographicRestrictionEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val stateCode: String,
    val stateName: String,
    val participationStatus: String = "UNKNOWN",
    val promoEntryStatus: String = "UNKNOWN",
    val redemptionStatus: String = "UNKNOWN",
    val restrictedGameCategories: String? = null,
    val legalUncertaintyNote: String? = null,
    val sourceUrl: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "redemption_methods",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId")]
)
data class RedemptionMethodEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val methodName: String,
    val minCashoutUsd: Double? = null,
    val publishedProcessingTime: String? = null,
    val confirmedProcessingTime: String? = null,
    val feeDescription: String? = null,
    val kycRequired: String = "UNKNOWN",
    val restrictions: String? = null,
    val sourceUrl: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "payout_evidence",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId"), Index("fingerprintHash")]
)
data class PayoutEvidenceEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val title: String,
    val summary: String,
    val sourceUrl: String,
    val evidenceClassification: String,
    val evidenceCategory: String,
    val verificationStatus: String = "UNVERIFIED",
    val confidenceLevel: Double = 0.3,
    val isPositive: Boolean? = null,
    val publishedAt: Long? = null,
    val collectedAt: Long = System.currentTimeMillis(),
    val amountUsd: Double? = null,
    val processingDaysReported: Double? = null,
    val fingerprintHash: String,
    val isSyndicatedDuplicate: Boolean = false
)

@Entity(
    tableName = "consumer_reports",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId")]
)
data class ConsumerReportEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val reportType: String,
    val summary: String,
    val sourceName: String,
    val sourceUrl: String,
    val severity: String = "MEDIUM",
    val isResolved: Boolean = false,
    val reportedAt: Long? = null,
    val collectedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "source_documents",
    indices = [Index("platformId"), Index(value = ["normalizedUrl"], unique = true)]
)
data class SourceDocumentEntity(
    @PrimaryKey val id: String,
    val platformId: String? = null,
    val url: String,
    val normalizedUrl: String,
    val documentType: String,
    val title: String,
    val excerpt: String,
    val contentHash: String,
    val httpStatus: Int? = null,
    val robotsAllowed: Boolean = true,
    val publishedAt: Long? = null,
    val collectedAt: Long = System.currentTimeMillis(),
    val lastChangedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "verification_records",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId")]
)
data class VerificationRecordEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val verificationType: String,
    val previousStatus: String? = null,
    val newStatus: String,
    val notes: String,
    val sourceUrl: String? = null,
    val verifiedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "score_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId"), Index("capturedAt")]
)
data class ScoreSnapshotEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val overallScore: Double,
    val payoutReliabilityScore: Double,
    val evidenceConfidence: Double,
    val freeEntryAccessibilityScore: Double,
    val redemptionAccessibilityScore: Double,
    val promoValueScore: Double,
    val geoEligibilityScore: Double,
    val termsTransparencyScore: Double,
    val eligibilityClass: String,
    val methodologyWeightsJson: String,
    val minCashoutUsd: Double? = null,
    val capturedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "discovery_events",
    indices = [Index("occurredAt"), Index("eventType")]
)
data class DiscoveryEventEntity(
    @PrimaryKey val id: String,
    val platformId: String? = null,
    val platformName: String? = null,
    val eventType: String,
    val title: String,
    val detail: String,
    val sourceUrl: String? = null,
    val isError: Boolean = false,
    val occurredAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_saved_searches")
data class UserSavedSearchEntity(
    @PrimaryKey val id: String,
    val name: String,
    val queryText: String,
    val filterJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "user_alerts",
    indices = [Index("createdAt"), Index("isRead")]
)
data class UserAlertEntity(
    @PrimaryKey val id: String,
    val platformId: String? = null,
    val alertType: String,
    val title: String,
    val message: String,
    val sourceUrl: String? = null,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "redemption_records",
    indices = [Index("platformName"), Index("status")]
)
data class RedemptionRecordEntity(
    @PrimaryKey val id: String,
    val platformId: String? = null,
    val platformName: String,
    val gameTitle: String,
    val participationDate: Long,
    val reportedWinningsUsd: Double,
    val redemptionRequestDate: Long? = null,
    val redemptionMethod: String,
    val amountRequestedUsd: Double,
    val amountReceivedUsd: Double? = null,
    val processingTimeHours: Double? = null,
    val status: String = "NOT_REQUESTED",
    val encryptedNotes: String = "",
    val attachmentLocalPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "discovery_queue",
    indices = [Index("status"), Index("scheduledAt")]
)
data class DiscoveryQueueEntity(
    @PrimaryKey val id: String,
    val targetUrl: String,
    val taskType: String,
    val querySource: String,
    val priority: Int = 1,
    val status: String = "PENDING",
    val retryCount: Int = 0,
    val lastError: String? = null,
    val scheduledAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
