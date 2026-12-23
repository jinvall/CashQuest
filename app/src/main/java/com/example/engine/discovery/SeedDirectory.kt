package com.example.engine.discovery

import com.example.core.model.DiscoveryTaskType
import com.example.core.security.UrlValidator
import com.example.data.database.DiscoveryQueueEntity

data class SeedUrl(
    val label: String,
    val url: String,
    val category: String,
    val priority: Int = 2
)

/**
 * Curated real public HTTPS URLs covering sweepstakes/social-gaming platforms,
 * official rules pages, regulatory agencies, consumer review directories, and
 * community RSS feeds.
 *
 * All URLs are queued strictly as PENDING targets for live crawling and source
 * verification — no payout claims or scores are fabricated prior to inspection.
 */
object SeedDirectory {

    val DEFAULT_RSS_FEEDS: List<String> = listOf(
        "https://www.reddit.com/r/sweepstakes/.rss",
        "https://www.reddit.com/r/SweepstakesSideHustle/.rss",
        "https://www.reddit.com/r/ChumbaCasino/.rss",
        "https://www.reddit.com/r/Pulsz/.rss",
        "https://www.reddit.com/r/beermoney/.rss"
    )

    val DEFAULT_SEED_QUERIES: List<String> = listOf(
        "no purchase necessary cash prizes official sweepstakes rules",
        "free sweepstakes casino daily credits AMOE mail in entry",
        "sweepstakes casino minimum redemption processing time",
        "free slot games redeemable sweeps coins official rules",
        "zero deposit redeemable cash sweepstakes complaints reviews",
        "new sweepstakes casinos free daily bonus login rewards"
    )

    val PLATFORM_URLS: List<SeedUrl> = listOf(
        SeedUrl("Chumba Casino", "https://www.chumbacasino.com", "Platform", 4),
        SeedUrl("Chumba Sweeps Rules", "https://www.chumbacasino.com/sweeps-rules", "Official Rules", 5),
        SeedUrl("LuckyLand Slots", "https://www.luckylandslots.com", "Platform", 4),
        SeedUrl("Pulsz", "https://www.pulsz.com", "Platform", 4),
        SeedUrl("Pulsz Sweeps Rules", "https://www.pulsz.com/sweepstakes-rules", "Official Rules", 5),
        SeedUrl("WOW Vegas", "https://www.wowvegas.com", "Platform", 4),
        SeedUrl("McLuck", "https://www.mcluck.com", "Platform", 4),
        SeedUrl("Stake.us", "https://stake.us", "Platform", 4),
        SeedUrl("High 5 Casino", "https://high5casino.com", "Platform", 4),
        SeedUrl("Global Poker", "https://globalpoker.com", "Platform", 3),
        SeedUrl("Crown Coins Casino", "https://crowncoinscasino.com", "Platform", 4),
        SeedUrl("Hello Millions", "https://www.hellomillions.com", "Platform", 3),
        SeedUrl("RealPrize", "https://www.realprize.com", "Platform", 3),
        SeedUrl("Modo.us", "https://modo.us", "Platform", 3),
        SeedUrl("Zula Casino", "https://www.zulacasino.com", "Platform", 3),
        SeedUrl("Fortune Coins", "https://www.fortunecoins.com", "Platform", 3),
        SeedUrl("Sportzino", "https://sportzino.com", "Platform", 3),
        SeedUrl("Funrize", "https://funrize.com", "Platform", 3)
    )

    val RESEARCH_URLS: List<SeedUrl> = listOf(
        SeedUrl("FTC Advertising & Promo Guidance", "https://www.ftc.gov/business-guidance/resources/advertising-faqs-guide-small-business", "Regulatory", 3),
        SeedUrl("WA State AG Gambling Info", "https://www.atg.wa.gov/gambling", "Regulatory", 3),
        SeedUrl("BBB Sweepstakes Lookup", "https://www.bbb.org/search?find_text=sweepstakes", "Complaints", 3),
        SeedUrl("CFPB Consumer Portal", "https://www.consumerfinance.gov/consumer-tools/", "Consumer Protection", 2),
        SeedUrl("Trustpilot Sweepstakes Search", "https://www.trustpilot.com/search?query=sweepstakes+casino", "Reviews", 3),
        SeedUrl("USAGov Scams & Fraud", "https://www.usa.gov/scams-and-fraud", "Consumer Protection", 2),
        SeedUrl("r/sweepstakes Community", "https://www.reddit.com/r/sweepstakes/", "Community", 2),
        SeedUrl("r/SweepstakesSideHustle", "https://www.reddit.com/r/SweepstakesSideHustle/", "Community", 2),
        SeedUrl("r/ChumbaCasino Community", "https://www.reddit.com/r/ChumbaCasino/", "Community", 2)
    )

    val DEFAULT_PUBLIC_URLS: List<SeedUrl> = PLATFORM_URLS + RESEARCH_URLS

    fun defaultRssFeedsText(): String = DEFAULT_RSS_FEEDS.joinToString("\n")

    fun defaultSeedQueriesText(): String = DEFAULT_SEED_QUERIES.joinToString("\n")

    fun buildInitialQueueItems(): List<DiscoveryQueueEntity> {
        val rssItems = DEFAULT_RSS_FEEDS.map { feed ->
            DiscoveryQueueEntity(
                id = UrlValidator.stableId("q", feed),
                targetUrl = feed,
                taskType = DiscoveryTaskType.NEW_DISCOVERY.name,
                querySource = "Auto-seed RSS Feed",
                priority = 5
            )
        }
        val urlItems = DEFAULT_PUBLIC_URLS.map { seed ->
            DiscoveryQueueEntity(
                id = UrlValidator.stableId("q", seed.url),
                targetUrl = seed.url,
                taskType = DiscoveryTaskType.NEW_DISCOVERY.name,
                querySource = "Auto-seed (${seed.category}): ${seed.label}",
                priority = seed.priority
            )
        }
        return rssItems + urlItems
    }
}
