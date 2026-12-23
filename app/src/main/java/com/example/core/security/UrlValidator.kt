package com.example.core.security

import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

object UrlValidator {

    private val trackingParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "gclid", "fbclid", "ref", "aff", "affiliate", "btag", "clickid"
    )

    private val blockedHosts = setOf(
        "localhost", "127.0.0.1", "0.0.0.0", "::1", "169.254.169.254"
    )

    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        val normalized = rawUrl.trim()
        if (normalized.isEmpty() || normalized.length > 2048) return false
        return runCatching {
            val uri = URI(normalized)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            if (scheme != "https") return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            if (host.isBlank() || host in blockedHosts) return false
            if (host.endsWith(".local") || host.endsWith(".internal")) return false
            if (isPrivateIpLiteral(host)) return false
            true
        }.getOrDefault(false)
    }

    fun isSafeBackendUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return isSafeHttpsUrl(trimmed)
    }

    fun normalizeUrl(rawUrl: String): String? {
        val candidate = rawUrl.trim().let {
            if (!it.startsWith("https://", ignoreCase = true) && !it.startsWith("http://", ignoreCase = true)) {
                "https://$it"
            } else {
                it
            }
        }
        if (!isSafeHttpsUrl(candidate)) return null
        return runCatching {
            val uri = URI(candidate)
            val host = uri.host.lowercase(Locale.US).removePrefix("www.")
            val path = (uri.path ?: "").trimEnd('/').ifEmpty { "" }
            val query = uri.rawQuery?.split("&")
                ?.filter { pair ->
                    val key = pair.substringBefore("=").lowercase(Locale.US)
                    key.isNotBlank() && key !in trackingParams
                }
                ?.sorted()
                ?.joinToString("&")
                ?.takeIf { it.isNotEmpty() }
            buildString {
                append("https://").append(host).append(path)
                if (query != null) append("?").append(query)
            }
        }.getOrNull()
    }

    fun extractDomain(rawUrl: String): String {
        val normalized = normalizeUrl(rawUrl) ?: return rawUrl.lowercase(Locale.US)
        return runCatching {
            URI(normalized).host.lowercase(Locale.US).removePrefix("www.")
        }.getOrDefault(rawUrl.lowercase(Locale.US))
    }

    fun extractOrigin(rawUrl: String): String? {
        if (!isSafeHttpsUrl(rawUrl)) return null
        return runCatching {
            val uri = URI(rawUrl)
            "https://${uri.host.lowercase(Locale.US)}"
        }.getOrNull()
    }

    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun stableId(prefix: String, key: String): String {
        val hash = sha256(key.lowercase(Locale.US).trim()).take(16)
        return "${prefix}_$hash"
    }

    fun sanitizeDisplayHost(rawUrl: String): String {
        return extractDomain(rawUrl).take(64)
    }

    private fun isPrivateIpLiteral(host: String): Boolean {
        val ipRegex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
        if (!ipRegex.matches(host)) return false
        return runCatching {
            val addr = InetAddress.getByName(host)
            addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress ||
                addr.isAnyLocalAddress || addr.isMulticastAddress
        }.getOrDefault(true)
    }
}
