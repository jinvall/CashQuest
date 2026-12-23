package com.example.engine.eligibility

import com.example.core.model.AnswerState
import com.example.core.model.EligibilityClass
import com.example.core.security.UrlValidator
import com.example.data.database.EligibilityRuleEntity

data class EligibilityEvaluation(
    val eligibilityClass: EligibilityClass,
    val reason: String,
    val freeEntryAccessibilityScore: Double,
    val termsTransparencyScore: Double,
    val answeredCount: Int
)

object EligibilityEngine {

    val MANDATORY_QUESTIONS: List<Pair<Int, String>> = listOf(
        1 to "Can someone participate without depositing money?",
        2 to "Can someone participate without purchasing anything?",
        3 to "Are free credits actually available?",
        4 to "Can those credits generate redeemable prizes?",
        5 to "Is a paid account upgrade necessary?",
        6 to "Is a paid membership necessary?",
        7 to "Are there minimum play requirements?",
        8 to "Are there promotional entry restrictions?",
        9 to "Are there redemption restrictions?",
        10 to "Is identity verification required?",
        11 to "Are there geographic restrictions?",
        12 to "Are there age restrictions?",
        13 to "Is the promotion currently active?",
        14 to "Are there any fees associated with redemption?"
    )

    fun buildDefaultUnknownRules(platformId: String, sourceUrl: String? = null): List<EligibilityRuleEntity> {
        return MANDATORY_QUESTIONS.map { (num, text) ->
            EligibilityRuleEntity(
                id = UrlValidator.stableId("elig", "$platformId:$num"),
                platformId = platformId,
                questionNumber = num,
                questionText = text,
                answerState = AnswerState.UNKNOWN.name,
                evidenceSummary = "Insufficient verified source text collected for this requirement.",
                sourceUrl = sourceUrl
            )
        }
    }

    /**
     * Evaluates a platform strictly from documented answers.
     * Unknown answers remain UNKNOWN and are never assumed to be affirmative.
     */
    fun evaluate(
        rules: List<EligibilityRuleEntity>,
        isPlatformActive: Boolean = true,
        allPromosExpired: Boolean = false,
        hasExplicitNonCashOnlyStatement: Boolean = false
    ): EligibilityEvaluation {
        val byNum = rules.associateBy { it.questionNumber }
        fun ans(q: Int): AnswerState = AnswerState.fromName(byNum[q]?.answerState)

        val noDeposit = ans(1)
        val noPurchase = ans(2)
        val freeCredits = ans(3)
        val redeemable = ans(4)
        val paidUpgradeReq = ans(5)
        val paidMembershipReq = ans(6)
        val minPlayReq = ans(7)
        val promoEntryRestr = ans(8)
        val redemptionRestr = ans(9)
        val kycReq = ans(10)
        val feeReq = ans(14)
        val activePromo = ans(13)

        val answeredCount = MANDATORY_QUESTIONS.count { (num, _) -> ans(num) != AnswerState.UNKNOWN }
        val termsTransparency = (answeredCount.toDouble() / MANDATORY_QUESTIONS.size.toDouble()) * 100.0

        // Inactive or expired takes precedence over promotional claims
        if (!isPlatformActive || activePromo == AnswerState.NO || allPromosExpired) {
            return EligibilityEvaluation(
                eligibilityClass = EligibilityClass.CLASS_F,
                reason = if (!isPlatformActive) {
                    "Platform marked inactive or unreachable."
                } else {
                    "Promotional opportunity has expired or is no longer active."
                },
                freeEntryAccessibilityScore = 0.0,
                termsTransparencyScore = termsTransparency,
                answeredCount = answeredCount
            )
        }

        // Purchase-dependent checks (Class D)
        if (noDeposit == AnswerState.NO ||
            noPurchase == AnswerState.NO ||
            paidUpgradeReq == AnswerState.YES ||
            paidMembershipReq == AnswerState.YES
        ) {
            val triggers = buildList {
                if (noDeposit == AnswerState.NO) add("deposit required")
                if (noPurchase == AnswerState.NO) add("purchase required")
                if (paidUpgradeReq == AnswerState.YES) add("paid account upgrade required")
                if (paidMembershipReq == AnswerState.YES) add("paid membership required")
            }.joinToString(", ")
            return EligibilityEvaluation(
                eligibilityClass = EligibilityClass.CLASS_D,
                reason = "Purchase-dependent opportunity ($triggers). Excluded from qualifying zero-cost rankings.",
                freeEntryAccessibilityScore = 10.0,
                termsTransparencyScore = termsTransparency,
                answeredCount = answeredCount
            )
        }

        // Non-cash free play (Class C)
        if (redeemable == AnswerState.NO || hasExplicitNonCashOnlyStatement) {
            return EligibilityEvaluation(
                eligibilityClass = EligibilityClass.CLASS_C,
                reason = "Free play documented, but rewards are virtual/noncash and cannot be redeemed for withdrawable cash.",
                freeEntryAccessibilityScore = 30.0,
                termsTransparencyScore = termsTransparency,
                answeredCount = answeredCount
            )
        }

        // Check if we have sufficient verified free-entry + cash-redemption documentation
        val coreVerifiedFree = noDeposit == AnswerState.YES &&
            noPurchase == AnswerState.YES &&
            freeCredits == AnswerState.YES &&
            redeemable == AnswerState.YES &&
            paidUpgradeReq != AnswerState.UNKNOWN &&
            paidMembershipReq != AnswerState.UNKNOWN

        val hasConditions = minPlayReq == AnswerState.YES ||
            minPlayReq == AnswerState.CONDITIONAL ||
            promoEntryRestr == AnswerState.YES ||
            promoEntryRestr == AnswerState.CONDITIONAL ||
            redemptionRestr == AnswerState.YES ||
            redemptionRestr == AnswerState.CONDITIONAL ||
            kycReq == AnswerState.YES ||
            feeReq == AnswerState.YES

        // Calculate free-entry accessibility score from documented factors
        var accessScore = 0.0
        if (noDeposit == AnswerState.YES) accessScore += 25.0
        if (noPurchase == AnswerState.YES) accessScore += 25.0
        if (freeCredits == AnswerState.YES) accessScore += 20.0
        if (redeemable == AnswerState.YES) accessScore += 15.0
        if (paidUpgradeReq == AnswerState.NO) accessScore += 5.0
        if (paidMembershipReq == AnswerState.NO) accessScore += 5.0
        if (feeReq == AnswerState.NO) accessScore += 5.0
        if (hasConditions) accessScore = (accessScore - 10.0).coerceAtLeast(0.0)

        return when {
            coreVerifiedFree && !hasConditions -> EligibilityEvaluation(
                eligibilityClass = EligibilityClass.CLASS_A,
                reason = "Zero-purchase, zero-deposit free credits documented with eligible path to withdrawable cash.",
                freeEntryAccessibilityScore = accessScore.coerceIn(0.0, 100.0),
                termsTransparencyScore = termsTransparency,
                answeredCount = answeredCount
            )

            (noDeposit == AnswerState.YES || noPurchase == AnswerState.YES) &&
                (freeCredits == AnswerState.YES || freeCredits == AnswerState.CONDITIONAL) &&
                (redeemable == AnswerState.YES || redeemable == AnswerState.CONDITIONAL) -> EligibilityEvaluation(
                eligibilityClass = EligibilityClass.CLASS_B,
                reason = buildString {
                    append("Free entry documented, but redemption conditions apply")
                    val conds = buildList {
                        if (minPlayReq == AnswerState.YES || minPlayReq == AnswerState.CONDITIONAL) add("minimum play")
                        if (kycReq == AnswerState.YES) add("identity verification")
                        if (redemptionRestr == AnswerState.YES || redemptionRestr == AnswerState.CONDITIONAL) add("redemption restrictions")
                        if (promoEntryRestr == AnswerState.YES || promoEntryRestr == AnswerState.CONDITIONAL) add("entry restrictions")
                        if (feeReq == AnswerState.YES) add("redemption fees")
                        if (paidUpgradeReq == AnswerState.UNKNOWN) add("upgrade terms unconfirmed")
                    }
                    if (conds.isNotEmpty()) append(": ${conds.joinToString(", ")}")
                    append(".")
                },
                freeEntryAccessibilityScore = accessScore.coerceIn(0.0, 90.0),
                termsTransparencyScore = termsTransparency,
                answeredCount = answeredCount
            )

            else -> EligibilityEvaluation(
                eligibilityClass = EligibilityClass.CLASS_E,
                reason = "Insufficient verified documentation to establish free participation and cash redemption ($answeredCount/${MANDATORY_QUESTIONS.size} rules confirmed).",
                freeEntryAccessibilityScore = (accessScore * 0.6).coerceIn(0.0, 60.0),
                termsTransparencyScore = termsTransparency,
                answeredCount = answeredCount
            )
        }
    }
}
