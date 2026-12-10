package com.milagro.browser

import java.net.URI
import java.util.Locale

/**
 * Matches the supported, deliberately small userscript match-pattern grammar.
 *
 * Supported examples:
 *   https://example.com/*
 *   *://*.example.com/app/*
 *   <all_urls>
 *
 * Only HTTP and HTTPS documents are eligible for injection.
 */
internal object UserScriptMatcher {
    private val validPattern = Regex(
        """^(?:\\*|https?)://(?:\\*|\\*\\.[A-Za-z0-9.-]+|[A-Za-z0-9.-]+)(?::[0-9]{1,5})?/.*$""",
        RegexOption.IGNORE_CASE
    )

    fun isValidPattern(pattern: String): Boolean {
        val value = pattern.trim()
        if (value == "<all_urls>") return true
        if (!validPattern.matches(value)) return false

        val authority = value.substringAfter("://").substringBefore('/')
        val port = authority.substringAfterLast(':', "").takeIf { ':' in authority }
        return port == null || port.toIntOrNull()?.let { it in 1..65535 } == true
    }

    fun matches(pattern: String, targetUrl: String): Boolean {
        val value = pattern.trim()
        if (!isValidPattern(value)) return false

        val uri = try {
            URI(targetUrl)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (value == "<all_urls>") return true

        val separator = value.indexOf("://")
        val schemePattern = value.substring(0, separator).lowercase(Locale.ROOT)
        if (schemePattern != "*" && schemePattern != scheme) return false

        val authorityAndPath = value.substring(separator + 3)
        val slash = authorityAndPath.indexOf('/')
        if (slash < 0) return false
        val authority = authorityAndPath.substring(0, slash)
        val hostPattern = authority.substringBeforeLast(':', authority).lowercase(Locale.ROOT)
        val portText = authority.substringAfterLast(':', "").takeIf { ':' in authority }
        if (portText != null && uri.port != portText.toIntOrNull()) return false

        val hostMatches = when {
            hostPattern == "*" -> true
            hostPattern.startsWith("*.") -> {
                val domain = hostPattern.removePrefix("*.")
                host == domain || host.endsWith(".$domain")
            }
            else -> host == hostPattern
        }
        if (!hostMatches) return false

        val pathPattern = authorityAndPath.substring(slash)
        val path = uri.rawPath?.ifBlank { "/" } ?: "/"
        return wildcardMatches(pathPattern, path)
    }

    private fun wildcardMatches(pattern: String, value: String): Boolean {
        val regex = buildString {
            append('^')
            pattern.forEach { character ->
                if (character == '*') append(".*") else append(Regex.escape(character.toString()))
            }
            append('$')
        }
        return Regex(regex).matches(value)
    }
}
