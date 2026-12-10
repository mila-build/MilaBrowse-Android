package com.milagro.browser

import java.net.URI
import java.util.Locale

/**
 * Matches the supported browser userscript subset:
 *   a wildcard-scheme match for example.com across any path
 *   a wildcard-subdomain match for HTTPS example.com article paths
 *   <all_urls>
 *
 * Scheme, host and path are all checked. This deliberately avoids the previous
 * host-only matching that ran scripts on unrelated paths of the same website.
 */
internal object UserScriptMatcher {
    fun matches(pattern: String, url: String): Boolean {
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            return false
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if ((scheme != "http" && scheme != "https") || host.isBlank()) return false

        val value = pattern.trim()
        if (value.isBlank() || value == "*://*/*" || value == "<all_urls>") return true

        val delimiter = value.indexOf("://")
        if (delimiter < 0) return globMatches(value.lowercase(Locale.ROOT), host)
        if (value.length > 512) return false

        val schemePattern = value.substring(0, delimiter).lowercase(Locale.ROOT)
        if (schemePattern != "*" && schemePattern != scheme) return false

        val hostAndPath = value.substring(delimiter + 3)
        val pathStart = hostAndPath.indexOf('/')
        val authorityPattern = if (pathStart < 0) hostAndPath else hostAndPath.substring(0, pathStart)
        val pathPattern = if (pathStart < 0) "/*" else hostAndPath.substring(pathStart)

        val portSeparator = authorityPattern.lastIndexOf(':')
        val explicitPort = if (portSeparator > 0) {
            authorityPattern.substring(portSeparator + 1).toIntOrNull()
        } else null
        val hostPattern = if (explicitPort != null) {
            authorityPattern.substring(0, portSeparator)
        } else {
            authorityPattern
        }

        if (explicitPort != null) {
            val actualPort = if (uri.port >= 0) uri.port else if (scheme == "https") 443 else 80
            if (actualPort != explicitPort) return false
        }

        val hostMatches = when {
            hostPattern == "*" -> true
            hostPattern.startsWith("*.") -> {
                val base = hostPattern.removePrefix("*.")
                host == base || host.endsWith(".$base")
            }
            else -> globMatches(hostPattern.lowercase(Locale.ROOT), host)
        }
        if (!hostMatches) return false

        val requestPath = (uri.rawPath?.takeIf { it.isNotBlank() } ?: "/") +
            (uri.rawQuery?.let { "?$it" } ?: "")
        return globMatches(pathPattern, requestPath)
    }

    private fun globMatches(pattern: String, value: String): Boolean {
        val regex = buildString {
            append('^')
            pattern.forEach { character ->
                when (character) {
                    '*' -> append(".*")
                    // URL query delimiters are literal in match patterns.
                    '?' -> append(Regex.escape("?"))
                    else -> append(Regex.escape(character.toString()))
                }
            }
            append('$')
        }
        return try {
            Regex(regex, RegexOption.IGNORE_CASE).matches(value)
        } catch (_: Exception) {
            false
        }
    }
}
