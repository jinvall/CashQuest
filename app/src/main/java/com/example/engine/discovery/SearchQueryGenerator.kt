package com.example.engine.discovery

object SearchQueryGenerator {

    val DEFAULT_THEMES: List<String> = listOf(
        "free slots real cash no deposit",
        "no purchase necessary cash prizes sweepstakes",
        "free sweepstakes casino daily credits AMOE",
        "free slot games cash redemption terms",
        "free promotional casino entries official rules",
        "sweepstakes platforms free redemption minimum cashout",
        "zero deposit redeemable slot promotions",
        "free entry jackpot sweepstakes official rules",
        "no cost casino promotional offers mail in entry",
        "sweepstakes casino redemption proof withdrawal timeline"
    )

    fun generateQueries(
        customSeedQueries: String = "",
        discoveredBrandNames: List<String> = emptyList(),
        maxQueries: Int = 6
    ): List<String> {
        val custom = customSeedQueries.lines()
            .map { it.trim() }
            .filter { it.length >= 4 }

        val brandFollowUps = discoveredBrandNames
            .take(3)
            .flatMap { brand ->
                listOf(
                    "\"$brand\" sweepstakes official rules no purchase necessary",
                    "\"$brand\" redemption withdrawal timeline complaints"
                )
            }

        return (custom + DEFAULT_THEMES + brandFollowUps)
            .distinctBy { it.lowercase() }
            .take(maxQueries.coerceIn(1, 20))
    }
}

/**
 * Lightweight RFC 9309 robots.txt evaluator for User-agent: * rules.
 */
data class RobotsPolicy(
    val disallowedPrefixes: List<String>,
    val allowedPrefixes: List<String> = emptyList()
) {
    fun isAllowed(path: String): Boolean {
        val normalized = if (path.startsWith("/")) path else "/$path"
        val longestDisallow = disallowedPrefixes
            .filter { it.isNotEmpty() && (it == "/" || normalized.startsWith(it)) }
            .maxOfOrNull { it.length } ?: -1
        if (longestDisallow < 0) return true
        val longestAllow = allowedPrefixes
            .filter { it.isNotEmpty() && normalized.startsWith(it) }
            .maxOfOrNull { it.length } ?: -1
        return longestAllow >= longestDisallow
    }

    companion object {
        val ALLOW_ALL = RobotsPolicy(emptyList(), emptyList())

        fun parse(content: String): RobotsPolicy {
            var inWildcardSection = false
            val disallowed = mutableListOf<String>()
            val allowed = mutableListOf<String>()
            for (rawLine in content.lines()) {
                val line = rawLine.substringBefore("#").trim()
                if (line.isEmpty()) continue
                val key = line.substringBefore(":").trim().lowercase()
                val value = line.substringAfter(":", "").trim()
                when (key) {
                    "user-agent" -> {
                        inWildcardSection = value == "*" || value.equals("CashQuestRadar", ignoreCase = true)
                    }
                    "disallow" -> if (inWildcardSection && value.isNotEmpty()) {
                        disallowed.add(value)
                    }
                    "allow" -> if (inWildcardSection && value.isNotEmpty()) {
                        allowed.add(value)
                    }
                }
            }
            return RobotsPolicy(disallowed, allowed)
        }
    }
}
