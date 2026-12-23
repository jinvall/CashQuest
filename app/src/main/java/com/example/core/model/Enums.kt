package com.example.core.model

enum class EligibilityClass(
    val code: String,
    val label: String,
    val description: String,
    val qualifiesForPrimaryRanking: Boolean
) {
    CLASS_A(
        code = "A",
        label = "Verified Zero-Purchase Cash",
        description = "Documented free participation with an eligible path to withdrawable cash.",
        qualifiesForPrimaryRanking = true
    ),
    CLASS_B(
        code = "B",
        label = "Free Entry, Conditions Apply",
        description = "Free participation documented, but additional redemption conditions must be met.",
        qualifiesForPrimaryRanking = true
    ),
    CLASS_C(
        code = "C",
        label = "Free Play, Noncash Rewards",
        description = "Free gameplay exists, but rewards are virtual or not withdrawable cash.",
        qualifiesForPrimaryRanking = false
    ),
    CLASS_D(
        code = "D",
        label = "Purchase-Dependent",
        description = "A purchase, deposit, or paid participation is required for cash eligibility.",
        qualifiesForPrimaryRanking = false
    ),
    CLASS_E(
        code = "E",
        label = "Unverified",
        description = "Insufficient independent evidence to establish free participation and redemption eligibility.",
        qualifiesForPrimaryRanking = false
    ),
    CLASS_F(
        code = "F",
        label = "Inactive or Expired",
        description = "This opportunity is no longer active or has expired.",
        qualifiesForPrimaryRanking = false
    );

    companion object {
        fun fromName(value: String?): EligibilityClass =
            entries.firstOrNull { it.name == value } ?: CLASS_E
    }
}

enum class AnswerState(val label: String) {
    YES("Yes"),
    NO("No"),
    CONDITIONAL("Conditional"),
    UNKNOWN("Unknown");

    companion object {
        fun fromName(value: String?): AnswerState =
            entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

enum class VerificationStatus(val label: String) {
    VERIFIED("Verified"),
    PARTIALLY_VERIFIED("Partially Verified"),
    UNVERIFIED("Unverified"),
    EXPIRED("Expired"),
    RESTRICTED("Restricted"),
    UNDER_INVESTIGATION("Under Investigation");

    companion object {
        fun fromName(value: String?): VerificationStatus =
            entries.firstOrNull { it.name == value } ?: UNVERIFIED
    }
}

enum class EvidenceClassification(val label: String, val baseWeight: Double) {
    OFFICIAL_DOCUMENTATION("Official Documentation", 0.85),
    INDEPENDENT_VERIFIED("Independent Verified Evidence", 1.00),
    INDEPENDENT_REPORTED("Independent Reported Experience", 0.72),
    COMMUNITY_ANECDOTE("Community Anecdote", 0.42),
    PROMOTIONAL_CLAIM("Promotional Claim", 0.18),
    UNVERIFIED_CLAIM("Unverified Claim", 0.10),
    CONTRADICTORY_EVIDENCE("Contradictory Evidence", 0.80);

    companion object {
        fun fromName(value: String?): EvidenceClassification =
            entries.firstOrNull { it.name == value } ?: UNVERIFIED_CLAIM
    }
}

enum class EvidenceCategory(val label: String) {
    SUCCESSFUL_WITHDRAWAL("Successful Withdrawal"),
    REJECTED_WITHDRAWAL("Rejected Withdrawal"),
    WITHDRAWAL_DELAY("Withdrawal Delay"),
    ACCOUNT_CLOSURE("Account Closure"),
    OFFICIAL_POLICY("Official Redemption Policy"),
    REGULATORY_ACTION("Regulatory Action"),
    CONSUMER_COMPLAINT("Consumer Complaint"),
    PROMOTION_TERMS("Promotion / Terms"),
    GAME_MATH_RTP("Published Game Odds / RTP");

    companion object {
        fun fromName(value: String?): EvidenceCategory =
            entries.firstOrNull { it.name == value } ?: PROMOTION_TERMS
    }
}

enum class GameCategory(val label: String) {
    TRADITIONAL_SLOTS("Traditional Slots"),
    VIDEO_SLOTS("Video Slots"),
    PROGRESSIVE_JACKPOTS("Progressive Jackpots"),
    SWEEPSTAKES_SLOTS("Sweepstakes Slots"),
    INSTANT_WIN("Instant-Win Games"),
    SCRATCH_CARDS("Scratch-Card Games"),
    WHEEL_GAMES("Wheel Games"),
    PRIZE_DRAWS("Prize Draws"),
    OTHER_PROMOTIONAL("Other Promotional Formats");

    companion object {
        fun fromName(value: String?): GameCategory =
            entries.firstOrNull { it.name == value } ?: OTHER_PROMOTIONAL
    }
}

enum class PromotionType(val label: String) {
    DAILY_FREE_CREDITS("Daily Free Credits"),
    NEW_USER_FREE_ENTRY("New-User Free Entry"),
    RECURRING_FREE_ENTRY("Recurring Free Entry"),
    DAILY_LOGIN_BONUS("Daily Login Bonus"),
    FREE_PROMOTIONAL_ENTRY("Free Promotional Entry"),
    MAIL_IN_AMOE("Mail-In Entry (AMOE)"),
    SEASONAL("Seasonal Promotion"),
    LIMITED_TIME("Limited-Time Offer");

    companion object {
        fun fromName(value: String?): PromotionType =
            entries.firstOrNull { it.name == value } ?: FREE_PROMOTIONAL_ENTRY
    }
}

enum class GeoStatus(val label: String) {
    PERMITTED("Permitted"),
    RESTRICTED("Restricted"),
    ENTRY_ONLY("Entry Only (Redemption Restricted)"),
    UNCERTAIN("Uncertain Legal Status"),
    UNKNOWN("Unknown");

    companion object {
        fun fromName(value: String?): GeoStatus =
            entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

enum class RedemptionStatus(val label: String) {
    NOT_REQUESTED("Not Requested"),
    PENDING("Pending"),
    PROCESSING("Processing"),
    APPROVED("Approved"),
    COMPLETED("Completed"),
    REJECTED("Rejected"),
    DISPUTED("Disputed");

    companion object {
        fun fromName(value: String?): RedemptionStatus =
            entries.firstOrNull { it.name == value } ?: NOT_REQUESTED
    }
}

enum class AlertType(val label: String, val prefKey: String) {
    NEW_PLATFORM("New qualifying platform", "alert_new_platform"),
    NEW_ZERO_PURCHASE("New zero-purchase opportunity", "alert_new_zero_purchase"),
    NEW_FREE_CREDITS("New free promotional credits", "alert_new_free_credits"),
    PROMO_EXPIRING("Promotion expiring", "alert_promo_expiring"),
    THRESHOLD_CHANGED("Withdrawal threshold changed", "alert_threshold_changed"),
    NEW_PAYOUT_EVIDENCE("New payout evidence", "alert_new_payout_evidence"),
    NEGATIVE_REPORT("Negative consumer report", "alert_negative_report"),
    POLICY_CHANGED("Redemption policy changed", "alert_policy_changed"),
    GEO_CHANGED("Geographic eligibility changed", "alert_geo_changed"),
    DISQUALIFIED("Opportunity disqualified", "alert_disqualified"),
    RESTORED("Inactive platform restored", "alert_restored");

    companion object {
        fun fromName(value: String?): AlertType =
            entries.firstOrNull { it.name == value } ?: NEW_PLATFORM
    }
}

enum class RankingCategory(val label: String) {
    OVERALL("Best Overall Free-Entry"),
    PAYOUT_REPUTATION("Best Payout Reputation"),
    LOWEST_CASHOUT("Lowest Cashout Threshold"),
    DAILY_CREDITS("Best Daily Free Credits"),
    PROMO_ENTRIES("Best Free Promo Entries"),
    REDEMPTION_TRANSPARENCY("Best Redemption Transparency"),
    REDEMPTION_ACCESSIBILITY("Best Redemption Accessibility"),
    GEO_ACCESSIBILITY("Best Geographic Accessibility"),
    NEW_DISCOVERIES("New Discoveries"),
    RECENTLY_IMPROVED("Recently Improved")
}

enum class DiscoveryTaskType(val label: String, val intervalHours: Long) {
    NEW_DISCOVERY("New Discovery Search", 6L),
    PROMO_STATUS("Promotion Status Check", 12L),
    TERMS_REDEMPTION("Terms & Redemption Check", 24L),
    FULL_REASSESSMENT("Full Platform Reassessment", 168L),
    MANUAL_URL("Manual URL Audit", 0L)
}
