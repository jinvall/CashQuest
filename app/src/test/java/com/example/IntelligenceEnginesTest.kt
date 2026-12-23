package com.example

import com.example.core.model.AnswerState
import com.example.core.model.EligibilityClass
import com.example.core.model.EvidenceCategory
import com.example.core.model.EvidenceClassification
import com.example.core.model.GeoStatus
import com.example.core.model.RankingCategory
import com.example.core.security.UrlValidator
import com.example.data.database.ConsumerReportEntity
import com.example.data.database.EligibilityRuleEntity
import com.example.data.database.PayoutEvidenceEntity
import com.example.data.database.PlatformEntity
import com.example.data.preferences.RankingWeights
import com.example.engine.discovery.RobotsPolicy
import com.example.engine.discovery.WebExtractor
import com.example.engine.eligibility.EligibilityEngine
import com.example.engine.geography.GeographyEngine
import com.example.engine.payout.PayoutIntelligenceEngine
import com.example.engine.ranking.RankingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelligenceEnginesTest {

    private fun rule(q: Int, ans: AnswerState) = EligibilityRuleEntity(
        id = "r_$q",
        platformId = "p1",
        questionNumber = q,
        questionText = "Q$q",
        answerState = ans.name
    )

    @Test
    fun `eligibility classifies verified zero purchase as Class A`() {
        val rules = listOf(
            rule(1, AnswerState.YES),
            rule(2, AnswerState.YES),
            rule(3, AnswerState.YES),
            rule(4, AnswerState.YES),
            rule(5, AnswerState.NO),
            rule(6, AnswerState.NO),
            rule(7, AnswerState.NO),
            rule(8, AnswerState.NO),
            rule(9, AnswerState.NO),
            rule(10, AnswerState.NO),
            rule(13, AnswerState.YES),
            rule(14, AnswerState.NO)
        )
        val res = EligibilityEngine.evaluate(rules)
        assertEquals(EligibilityClass.CLASS_A, res.eligibilityClass)
        assertTrue(res.freeEntryAccessibilityScore >= 90.0)
    }

    @Test
    fun `eligibility classifies free entry with KYC and playthrough as Class B`() {
        val rules = listOf(
            rule(1, AnswerState.YES),
            rule(2, AnswerState.YES),
            rule(3, AnswerState.YES),
            rule(4, AnswerState.YES),
            rule(5, AnswerState.NO),
            rule(6, AnswerState.NO),
            rule(7, AnswerState.YES),
            rule(10, AnswerState.YES),
            rule(13, AnswerState.YES)
        )
        val res = EligibilityEngine.evaluate(rules)
        assertEquals(EligibilityClass.CLASS_B, res.eligibilityClass)
        assertTrue(res.reason.contains("minimum play"))
    }

    @Test
    fun `eligibility excludes purchase dependent as Class D`() {
        val rules = listOf(rule(1, AnswerState.NO), rule(2, AnswerState.NO), rule(13, AnswerState.YES))
        val res = EligibilityEngine.evaluate(rules)
        assertEquals(EligibilityClass.CLASS_D, res.eligibilityClass)
        assertFalse(res.eligibilityClass.qualifiesForPrimaryRanking)
    }

    @Test
    fun `eligibility keeps unknown answers as Class E instead of assuming free`() {
        val rules = EligibilityEngine.buildDefaultUnknownRules("p1")
        val res = EligibilityEngine.evaluate(rules)
        assertEquals(EligibilityClass.CLASS_E, res.eligibilityClass)
        assertEquals(0, res.answeredCount)
    }

    @Test
    fun `eligibility classifies expired promo as Class F`() {
        val rules = listOf(rule(1, AnswerState.YES), rule(13, AnswerState.NO))
        val res = EligibilityEngine.evaluate(rules, allPromosExpired = true)
        assertEquals(EligibilityClass.CLASS_F, res.eligibilityClass)
    }

    @Test
    fun `payout engine deduplicates syndicated evidence and preserves neutral missing data`() {
        val platform = PlatformEntity(
            id = "p1",
            brandName = "TestPlat",
            officialWebsite = "https://testplat.example",
            canonicalDomain = "testplat.example"
        )
        val emptyRes = PayoutIntelligenceEngine.evaluate(platform, emptyList(), emptyList())
        assertEquals(0.0, emptyRes.evidenceConfidence, 0.01)

        val ev1 = PayoutEvidenceEntity(
            id = "e1",
            platformId = "p1",
            title = "Verified ACH Payout",
            summary = "User confirmed bank redemption received in 3 business days.",
            sourceUrl = "https://review-one.example/report",
            evidenceClassification = EvidenceClassification.INDEPENDENT_VERIFIED.name,
            evidenceCategory = EvidenceCategory.SUCCESSFUL_WITHDRAWAL.name,
            isPositive = true,
            fingerprintHash = "dup_hash"
        )
        val ev2Dup = ev1.copy(id = "e2", sourceUrl = "https://review-syndicate.example/report")
        val ev3Distinct = ev1.copy(
            id = "e3",
            title = "Independent Forum Report",
            summary = "Second distinct source confirmed redemption payout.",
            sourceUrl = "https://forum-two.example/thread/9",
            fingerprintHash = "distinct_hash"
        )
        val scored = PayoutIntelligenceEngine.evaluate(platform, listOf(ev1, ev2Dup, ev3Distinct), emptyList())
        assertEquals(2, scored.corroboratedWithdrawalCount)
        assertTrue(scored.reliabilityScore > 70.0)
        assertTrue(scored.evidenceConfidence > 30.0)
    }

    @Test
    fun `payout engine penalizes unresolved high severity complaints`() {
        val platform = PlatformEntity(
            id = "p1",
            brandName = "RiskPlat",
            officialWebsite = "https://riskplat.example",
            canonicalDomain = "riskplat.example",
            minCashoutUsd = 50.0,
            termsUrl = "https://riskplat.example/terms"
        )
        val report = ConsumerReportEntity(
            id = "c1",
            platformId = "p1",
            reportType = "Unpaid Redemption",
            summary = "Denied without cause",
            sourceName = "Consumer Watch",
            sourceUrl = "https://watch.example/case1",
            severity = "HIGH",
            isResolved = false
        )
        val withComplaint = PayoutIntelligenceEngine.evaluate(platform, emptyList(), listOf(report))
        assertEquals(1, withComplaint.unresolvedComplaintCount)
        assertTrue((withComplaint.complaintComponent ?: 100.0) < 80.0)
    }

    @Test
    fun `ranking engine caps high promo score when evidence confidence is low`() {
        val plat = PlatformEntity(
            id = "p1",
            brandName = "HypePlat",
            officialWebsite = "https://hype.example",
            canonicalDomain = "hype.example",
            eligibilityClass = EligibilityClass.CLASS_A.name,
            minCashoutUsd = 10.0,
            hasActivePromo = true
        )
        val result = RankingEngine.computeScore(
            platform = plat,
            freeEntryScore = 100.0,
            payoutReliabilityScore = 90.0,
            evidenceConfidence = 10.0,
            termsTransparencyScore = 100.0,
            userGeoStatus = GeoStatus.PERMITTED,
            activePromoCount = 5,
            weights = RankingWeights()
        )
        assertTrue(result.antiHypeCapApplied)
        assertTrue(result.overallScore <= 55.0)
    }

    @Test
    fun `geography detects restricted states from official terms text`() {
        val text = "Offer void in Washington, Idaho, Michigan, and Nevada residents."
        val codes = GeographyEngine.detectRestrictedStatesFromText(text)
        assertTrue("WA" in codes)
        assertTrue("ID" in codes)
        assertTrue("MI" in codes)
        assertTrue("NV" in codes)
        assertEquals(GeoStatus.RESTRICTED, GeographyEngine.evaluateStateStatus(codes, "WA", true))
        assertEquals(GeoStatus.PERMITTED, GeographyEngine.evaluateStateStatus(codes, "TX", true))
    }

    @Test
    fun `robots policy and url validator enforce safe public crawling`() {
        val policy = RobotsPolicy.parse("User-agent: *\nDisallow: /private/\nAllow: /private/public-rules")
        assertFalse(policy.isAllowed("/private/account"))
        assertTrue(policy.isAllowed("/private/public-rules"))
        assertTrue(policy.isAllowed("/terms"))

        assertFalse(UrlValidator.isSafeHttpsUrl("http://example.com"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://127.0.0.1/admin"))
        assertTrue(UrlValidator.isSafeHttpsUrl("https://example.com/official-rules"))
        assertEquals("https://example.com/rules", UrlValidator.normalizeUrl("https://www.example.com/rules/?utm_source=test"))
    }

    @Test
    fun `web extractor parses terms metadata deterministically`() {
        val html = """
            <html><head><title>Aurora Sweepstakes - Official Rules</title></head>
            <body>
              <p>No purchase necessary. No deposit required. Daily free bonus credits available.</p>
              <p>Minimum redemption $25.00. Processing time 3-5 business days. No redemption fee.</p>
              <p>Identity verification required. Void in Washington and Idaho. Must be 18+.</p>
              <p>Mail-in AMOE option documented. RTP 96.2% theoretical.</p>
              <a href="https://aurora.example/terms">Terms and Conditions</a>
            </body></html>
        """.trimIndent()
        val parsed = WebExtractor().parseHtmlDocument("https://aurora.example/rules", html)
        assertEquals(AnswerState.YES, parsed.noPurchaseSignal)
        assertEquals(AnswerState.YES, parsed.noDepositSignal)
        assertEquals(AnswerState.YES, parsed.mailInEntryAvailable)
        assertEquals(AnswerState.YES, parsed.kycRequired)
        assertEquals(25.0, parsed.minCashoutUsd ?: 0.0, 0.01)
        assertTrue("WA" in parsed.restrictedStateCodes)
        assertNotNull(parsed.termsUrl)
        assertEquals("96.2%", parsed.publishedRtpRange)
    }

    @Test
    fun `ranking sort orders lowest cashout correctly with nulls last`() {
        val a = PlatformEntity("a", "A", "https://a.example", "a.example", minCashoutUsd = 50.0)
        val b = PlatformEntity("b", "B", "https://b.example", "b.example", minCashoutUsd = 10.0)
        val c = PlatformEntity("c", "C", "https://c.example", "c.example", minCashoutUsd = null)
        val sorted = RankingEngine.sortForCategory(listOf(a, c, b), RankingCategory.LOWEST_CASHOUT)
        assertEquals(listOf("b", "a", "c"), sorted.map { it.id })
    }

    @Test
    fun `seed directory auto populates valid public https urls and rss feeds`() {
        val items = com.example.engine.discovery.SeedDirectory.buildInitialQueueItems()
        assertTrue(items.size >= 8)
        assertTrue(items.all { UrlValidator.isSafeHttpsUrl(it.targetUrl) })
        assertTrue(com.example.engine.discovery.SeedDirectory.DEFAULT_RSS_FEEDS.all { UrlValidator.isSafeHttpsUrl(it) })
        assertTrue(com.example.engine.discovery.SeedDirectory.DEFAULT_SEED_QUERIES.isNotEmpty())
    }
}
