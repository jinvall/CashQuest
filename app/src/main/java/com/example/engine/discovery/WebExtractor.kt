package com.example.engine.discovery

import com.example.core.model.AnswerState
import com.example.core.model.GameCategory
import com.example.core.security.UrlValidator
import com.example.data.network.BackendClientFactory
import com.example.engine.geography.GeographyEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class SearchHit(
    val title: String,
    val url: String,
    val snippet: String,
    val provider: String
)

data class ExtractedPageIntelligence(
    val url: String,
    val normalizedUrl: String,
    val domain: String,
    val title: String,
    val description: String,
    val contentHash: String,
    val httpStatus: Int,
    val robotsAllowed: Boolean,
    val termsUrl: String?,
    val sweepstakesRulesUrl: String?,
    val minCashoutUsd: Double?,
    val publishedProcessingEstimate: String?,
    val withdrawalFeesInfo: String?,
    val kycRequired: AnswerState,
    val mailInEntryAvailable: AnswerState,
    val noDepositSignal: AnswerState,
    val noPurchaseSignal: AnswerState,
    val freeCreditsSignal: AnswerState,
    val redeemablePrizeSignal: AnswerState,
    val paidUpgradeSignal: AnswerState,
    val minPlayRequirement: AnswerState,
    val playthroughSummary: String?,
    val ageRestrictionSignal: AnswerState,
    val feeOnRedemptionSignal: AnswerState,
    val nonCashOnlySignal: Boolean,
    val dailyCreditsSummary: String?,
    val freeEntryMethodsSummary: String?,
    val publishedRtpRange: String?,
    val restrictedStateCodes: Set<String>,
    val detectedCategories: List<GameCategory>,
    val outboundUrls: List<String>,
    val excerpt: String,
    val bytesDownloaded: Long
)

class WebExtractor(
    private val client: OkHttpClient = BackendClientFactory.createOkHttp()
) {
    private val robotsCache = ConcurrentHashMap<String, RobotsPolicy>()
    private val lastHostFetchMs = ConcurrentHashMap<String, Long>()
    private val minHostDelayMs = 1200L

    private suspend fun throttleHost(host: String) {
        val last = lastHostFetchMs[host] ?: 0L
        val wait = minHostDelayMs - (System.currentTimeMillis() - last)
        if (wait > 0L) delay(wait)
        lastHostFetchMs[host] = System.currentTimeMillis()
    }

    suspend fun fetchRobotsPolicy(url: String): RobotsPolicy = withContext(Dispatchers.IO) {
        val origin = UrlValidator.extractOrigin(url) ?: return@withContext RobotsPolicy.ALLOW_ALL
        robotsCache[origin]?.let { return@withContext it }
        val robotsUrl = "$origin/robots.txt"
        val policy = runCatching {
            val req = Request.Builder().url(robotsUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty().take(65_536)
                    RobotsPolicy.parse(body)
                } else {
                    RobotsPolicy.ALLOW_ALL
                }
            }
        }.getOrDefault(RobotsPolicy.ALLOW_ALL)
        robotsCache[origin] = policy
        policy
    }

    /**
     * Queries public DuckDuckGo HTML search endpoint without API keys or bypassing restrictions.
     * Transparently returns Result.failure when unreachable or rate-limited.
     */
    suspend fun searchDuckDuckGoHtml(query: String, limit: Int = 8): Result<List<SearchHit>> =
        withContext(Dispatchers.IO) {
            runCatching {
                throttleHost("html.duckduckgo.com")
                val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
                val searchUrl = "https://html.duckduckgo.com/html/?q=$encoded"
                val req = Request.Builder()
                    .url(searchUrl)
                    .header("Accept", "text/html")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("Search provider HTTP ${resp.code}")
                    }
                    val html = resp.body?.string().orEmpty()
                    if (html.contains("captcha", ignoreCase = true) && !html.contains("result__a")) {
                        error("Search provider presented a verification challenge; skipping without bypass.")
                    }
                    val doc = Jsoup.parse(html, searchUrl)
                    doc.select("div.result").mapNotNull { el ->
                        val anchor = el.selectFirst("a.result__a") ?: return@mapNotNull null
                        val title = anchor.text().trim()
                        val rawHref = anchor.attr("href")
                        val resolvedUrl = resolveDuckDuckGoHref(rawHref) ?: return@mapNotNull null
                        if (!UrlValidator.isSafeHttpsUrl(resolvedUrl)) return@mapNotNull null
                        val snippet = el.selectFirst(".result__snippet")?.text()?.trim().orEmpty()
                        SearchHit(
                            title = title.ifEmpty { UrlValidator.extractDomain(resolvedUrl) },
                            url = resolvedUrl,
                            snippet = snippet,
                            provider = "DuckDuckGo Public HTML"
                        )
                    }.take(limit)
                }
            }
        }

    suspend fun fetchRssFeed(feedUrl: String, limit: Int = 10): Result<List<SearchHit>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!UrlValidator.isSafeHttpsUrl(feedUrl)) {
                    error("RSS feed URL must be a valid public HTTPS address.")
                }
                val domain = UrlValidator.extractDomain(feedUrl)
                throttleHost(domain)
                val req = Request.Builder().url(feedUrl).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("RSS HTTP ${resp.code}")
                    val xml = resp.body?.string().orEmpty().take(500_000)
                    val doc = Jsoup.parse(xml, feedUrl, org.jsoup.parser.Parser.xmlParser())
                    val items = doc.select("item, entry")
                    items.mapNotNull { item ->
                        val title = item.selectFirst("title")?.text()?.trim().orEmpty()
                        val link = item.selectFirst("link")?.text()?.trim()
                            ?.takeIf { it.startsWith("https://") }
                            ?: item.selectFirst("link")?.attr("href")?.trim()
                            ?: return@mapNotNull null
                        if (!UrlValidator.isSafeHttpsUrl(link)) return@mapNotNull null
                        val desc = item.selectFirst("description, summary")?.text()?.let {
                            Jsoup.parse(it).text().take(240)
                        }.orEmpty()
                        SearchHit(title = title.ifEmpty { link }, url = link, snippet = desc, provider = "RSS Feed")
                    }.take(limit)
                }
            }
        }

    suspend fun fetchSitemapUrls(sitemapUrl: String, limit: Int = 20): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!UrlValidator.isSafeHttpsUrl(sitemapUrl)) error("Sitemap must use HTTPS.")
                val req = Request.Builder().url(sitemapUrl).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Sitemap HTTP ${resp.code}")
                    val xml = resp.body?.string().orEmpty().take(1_000_000)
                    val doc = Jsoup.parse(xml, sitemapUrl, org.jsoup.parser.Parser.xmlParser())
                    doc.select("url > loc, sitemap > loc")
                        .mapNotNull { el -> UrlValidator.normalizeUrl(el.text().trim()) }
                        .distinct()
                        .take(limit)
                }
            }
        }

    suspend fun crawlAndExtract(rawUrl: String): Result<ExtractedPageIntelligence> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalizedUrl = UrlValidator.normalizeUrl(rawUrl)
                    ?: error("URL must be a public HTTPS address.")
                val uri = URI(normalizedUrl)
                val host = uri.host.lowercase()
                val path = uri.rawPath.ifEmpty { "/" }

                val policy = fetchRobotsPolicy(normalizedUrl)
                if (!policy.isAllowed(path)) {
                    error("Blocked by site robots.txt policy for $path")
                }

                throttleHost(host)
                val req = Request.Builder()
                    .url(normalizedUrl)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val status = resp.code
                    if (!resp.isSuccessful) {
                        error("HTTP $status while fetching $host")
                    }
                    val html = resp.body?.string().orEmpty().take(1_200_000)
                    val bytes = html.toByteArray(Charsets.UTF_8).size.toLong()
                    if (html.contains("cf-challenge", ignoreCase = true) ||
                        html.contains("g-recaptcha", ignoreCase = true) && html.length < 4000
                    ) {
                        error("Access restricted by anti-bot challenge; skipped without bypassing.")
                    }
                    parseHtmlDocument(normalizedUrl, html, status, bytes)
                }
            }
        }

    /**
     * Pure deterministic HTML intelligence extraction usable in JVM unit tests without network I/O.
     */
    fun parseHtmlDocument(
        normalizedUrl: String,
        html: String,
        httpStatus: Int = 200,
        bytesDownloaded: Long = html.toByteArray(Charsets.UTF_8).size.toLong()
    ): ExtractedPageIntelligence {
        val doc = Jsoup.parse(html, normalizedUrl)
        val domain = UrlValidator.extractDomain(normalizedUrl)
        val title = doc.title().trim().ifEmpty { domain }.take(120)
        val metaDesc = doc.selectFirst("meta[name=description]")?.attr("content")?.trim().orEmpty()
        doc.select("script, style, noscript, svg").remove()
        val bodyText = doc.body()?.text().orEmpty().replace(Regex("\\s+"), " ").trim()
        val combinedText = "$title. $metaDesc. $bodyText".take(60_000)
        val hash = UrlValidator.sha256(bodyText.take(25_000))

        val links = doc.select("a[href]").mapNotNull { a ->
            val href = a.absUrl("href").trim()
            if (href.isNotEmpty() && UrlValidator.isSafeHttpsUrl(href)) {
                href to a.text().trim().lowercase()
            } else null
        }

        val termsUrl = links.firstOrNull { (_, txt) ->
            txt.contains("terms") || txt.contains("t&c") || txt.contains("conditions")
        }?.first

        val sweepstakesRulesUrl = links.firstOrNull { (_, txt) ->
            txt.contains("sweepstakes") || txt.contains("sweeps rules") || txt.contains("official rules")
        }?.first

        val outboundUrls = links.map { it.first }
            .filter { UrlValidator.extractDomain(it) != domain }
            .distinct()
            .take(15)

        val lower = combinedText.lowercase()

        // Extract eligibility signals conservatively — leave UNKNOWN when absent
        val noDeposit = when {
            lower.contains("no deposit required") || lower.contains("no deposit necessary") || lower.contains("zero deposit") -> AnswerState.YES
            lower.contains("deposit required") || lower.contains("must deposit") -> AnswerState.NO
            else -> AnswerState.UNKNOWN
        }

        val noPurchase = when {
            lower.contains("no purchase necessary") || lower.contains("no purchase required") -> AnswerState.YES
            lower.contains("purchase required") || lower.contains("buy-in required") -> AnswerState.NO
            else -> AnswerState.UNKNOWN
        }

        val freeCredits = when {
            lower.contains("daily free") || lower.contains("daily bonus") || lower.contains("free spins") ||
                lower.contains("free sweeps coins") || lower.contains("free sc") || lower.contains("free credits") -> AnswerState.YES
            else -> AnswerState.UNKNOWN
        }

        val nonCashOnly = lower.contains("for entertainment purposes only") &&
            !lower.contains("redeemable") &&
            !lower.contains("cash prize") &&
            !lower.contains("real cash")

        val redeemable = when {
            nonCashOnly || lower.contains("no real money prizes") || lower.contains("virtual currency only") -> AnswerState.NO
            lower.contains("redeem") && (lower.contains("cash") || lower.contains("prize") || lower.contains("usd") || lower.contains("bank")) -> AnswerState.YES
            else -> AnswerState.UNKNOWN
        }

        val paidUpgrade = when {
            lower.contains("paid upgrade required") || lower.contains("subscription required to redeem") -> AnswerState.YES
            noPurchase == AnswerState.YES -> AnswerState.NO
            else -> AnswerState.UNKNOWN
        }

        val playthroughMatch = Regex("(?i)(\\d{1,2})x\\s*(?:playthrough|wagering|rollover)").find(combinedText)
        val minPlay = when {
            playthroughMatch != null -> AnswerState.YES
            lower.contains("no wagering") || lower.contains("no playthrough") -> AnswerState.NO
            else -> AnswerState.UNKNOWN
        }
        val playthroughSummary = playthroughMatch?.let { "${it.groupValues[1]}x playthrough requirement mentioned" }

        val kycRequired = when {
            lower.contains("identity verification") || lower.contains("kyc") ||
                lower.contains("government-issued id") || lower.contains("verify your identity") -> AnswerState.YES
            else -> AnswerState.UNKNOWN
        }

        val mailIn = when {
            lower.contains("mail-in") || lower.contains("mail in request") ||
                lower.contains("alternative method of entry") || lower.contains("amoe") || lower.contains("handwritten request") -> AnswerState.YES
            else -> AnswerState.UNKNOWN
        }

        val ageRestriction = when {
            lower.contains("18+") || lower.contains("18 years") || lower.contains("21+") || lower.contains("21 years") -> AnswerState.YES
            else -> AnswerState.UNKNOWN
        }

        val feeSignal = when {
            lower.contains("no redemption fee") || lower.contains("no withdrawal fee") || lower.contains("fee-free") -> AnswerState.NO
            lower.contains("redemption fee") || lower.contains("withdrawal fee") || lower.contains("processing fee") -> AnswerState.YES
            else -> AnswerState.UNKNOWN
        }
        val withdrawalFeesInfo = when (feeSignal) {
            AnswerState.NO -> "Page states no redemption/withdrawal fee."
            AnswerState.YES -> "Page references withdrawal/processing fees — verify official terms."
            else -> null
        }

        // Minimum cashout extraction
        val cashoutMatch = Regex(
            "(?i)(?:minimum\\s+(?:redemption|cashout|withdrawal|payout)|min\\.?\\s*redemption)[^$\\d]{0,24}\\$?\\s*(\\d{1,4}(?:\\.\\d{1,2})?)"
        ).find(combinedText)
        val minCashoutUsd = cashoutMatch?.groupValues?.get(1)?.toDoubleOrNull()
            ?.takeIf { it in 1.0..5000.0 }

        // Published processing estimate
        val procMatch = Regex(
            "(?i)(?:processing|payout|redemption)\\s+(?:time|takes|within)[^.]{0,30}(\\d{1,2}\\s*(?:-|to)\\s*\\d{1,2}\\s*(?:business\\s+)?days|\\d{1,2}\\s*(?:business\\s+)?days|\\d{1,2}\\s*hours|instant)"
        ).find(combinedText)
        val processingEstimate = procMatch?.groupValues?.get(1)?.trim()

        // RTP extraction (long-run theoretical measure only)
        val rtpMatch = Regex("(?i)RTP[^\\d]{0,16}(\\d{2}(?:\\.\\d{1,2})?\\s*%)").find(combinedText)
        val rtpRange = rtpMatch?.groupValues?.get(1)

        // Daily credits summary
        val dailyMatch = Regex("(?i)(daily\\s+(?:free\\s+)?(?:login\\s+)?(?:bonus|credits|coins|spins)[^.]{0,70})").find(combinedText)
        val dailySummary = dailyMatch?.groupValues?.get(1)?.trim()

        // Categories
        val categories = buildList {
            if (lower.contains("sweepstakes slot") || (lower.contains("sweepstakes") && lower.contains("slot"))) add(GameCategory.SWEEPSTAKES_SLOTS)
            if (lower.contains("video slot")) add(GameCategory.VIDEO_SLOTS)
            if (lower.contains("jackpot")) add(GameCategory.PROGRESSIVE_JACKPOTS)
            if (lower.contains("scratch")) add(GameCategory.SCRATCH_CARDS)
            if (lower.contains("instant win") || lower.contains("instant-win")) add(GameCategory.INSTANT_WIN)
            if (lower.contains("wheel")) add(GameCategory.WHEEL_GAMES)
            if (lower.contains("prize draw") || lower.contains("raffle")) add(GameCategory.PRIZE_DRAWS)
            if (lower.contains("slot") && isEmpty()) add(GameCategory.TRADITIONAL_SLOTS)
            if (isEmpty()) add(GameCategory.OTHER_PROMOTIONAL)
        }

        val restrictedStates = GeographyEngine.detectRestrictedStatesFromText(combinedText)

        val freeMethods = buildList {
            if (dailySummary != null) add("Daily bonus")
            if (mailIn == AnswerState.YES) add("Mail-in / AMOE")
            if (noDeposit == AnswerState.YES) add("No-deposit entry")
            if (noPurchase == AnswerState.YES) add("No-purchase sweepstakes")
        }.joinToString(" • ").ifEmpty { null }

        return ExtractedPageIntelligence(
            url = normalizedUrl,
            normalizedUrl = normalizedUrl,
            domain = domain,
            title = title,
            description = metaDesc.take(300),
            contentHash = hash,
            httpStatus = httpStatus,
            robotsAllowed = true,
            termsUrl = termsUrl,
            sweepstakesRulesUrl = sweepstakesRulesUrl,
            minCashoutUsd = minCashoutUsd,
            publishedProcessingEstimate = processingEstimate,
            withdrawalFeesInfo = withdrawalFeesInfo,
            kycRequired = kycRequired,
            mailInEntryAvailable = mailIn,
            noDepositSignal = noDeposit,
            noPurchaseSignal = noPurchase,
            freeCreditsSignal = freeCredits,
            redeemablePrizeSignal = redeemable,
            paidUpgradeSignal = paidUpgrade,
            minPlayRequirement = minPlay,
            playthroughSummary = playthroughSummary,
            ageRestrictionSignal = ageRestriction,
            feeOnRedemptionSignal = feeSignal,
            nonCashOnlySignal = nonCashOnly,
            dailyCreditsSummary = dailySummary,
            freeEntryMethodsSummary = freeMethods,
            publishedRtpRange = rtpRange,
            restrictedStateCodes = restrictedStates,
            detectedCategories = categories,
            outboundUrls = outboundUrls,
            excerpt = metaDesc.ifEmpty { bodyText.take(280) },
            bytesDownloaded = bytesDownloaded
        )
    }

    private fun resolveDuckDuckGoHref(href: String): String? {
        return runCatching {
            when {
                href.startsWith("//") -> {
                    val uri = URI("https:$href")
                    extractUddgParam(uri.rawQuery) ?: "https:$href"
                }
                href.startsWith("http") -> {
                    val uri = URI(href)
                    extractUddgParam(uri.rawQuery) ?: href
                }
                else -> {
                    val query = href.substringAfter("?", "")
                    extractUddgParam(query)
                }
            }
        }.getOrNull()
    }

    private fun extractUddgParam(rawQuery: String?): String? {
        if (rawQuery.isNullOrBlank()) return null
        val pair = rawQuery.split("&").firstOrNull { it.startsWith("uddg=") } ?: return null
        return java.net.URLDecoder.decode(pair.removePrefix("uddg="), Charsets.UTF_8.name())
    }
}
