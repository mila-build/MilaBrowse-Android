package com.milagro.browser

import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private fun adBlockHostMatches(host: String, suffix: String): Boolean =
    host == suffix || host.endsWith(".$suffix")

internal enum class AdBlockResourceType {
    DOCUMENT,
    IMAGE,
    SCRIPT,
    STYLESHEET,
    FONT,
    MEDIA,
    SUBDOCUMENT,
    XMLHTTPREQUEST,
    OTHER,
    UNKNOWN;

    companion object {
        private val filterOptions = mapOf(
            "document" to DOCUMENT,
            "image" to IMAGE,
            "script" to SCRIPT,
            "stylesheet" to STYLESHEET,
            "font" to FONT,
            "media" to MEDIA,
            "subdocument" to SUBDOCUMENT,
            "xmlhttprequest" to XMLHTTPREQUEST,
            "ping" to OTHER,
            "websocket" to OTHER,
            "webrtc" to OTHER,
            "object" to OTHER,
            "object-subrequest" to OTHER,
            "other" to OTHER
        )

        fun fromRequest(headers: Map<String, String>, rawUrl: String): AdBlockResourceType {
            val normalizedHeaders = headers.entries.associate {
                it.key.lowercase(Locale.ROOT) to it.value.lowercase(Locale.ROOT)
            }
            val destination = normalizedHeaders["sec-fetch-dest"].orEmpty()
            when (destination) {
                "document" -> return DOCUMENT
                "image" -> return IMAGE
                "script" -> return SCRIPT
                "style" -> return STYLESHEET
                "font" -> return FONT
                "audio", "video" -> return MEDIA
                "iframe", "frame", "object", "embed" -> return SUBDOCUMENT
            }

            val accept = normalizedHeaders["accept"].orEmpty()
            when {
                "image/" in accept -> return IMAGE
                "text/css" in accept -> return STYLESHEET
                "javascript" in accept -> return SCRIPT
                "video/" in accept || "audio/" in accept -> return MEDIA
                "application/json" in accept || "text/event-stream" in accept ->
                    return XMLHTTPREQUEST
            }

            val path = runCatching { URI(rawUrl).path.orEmpty().lowercase(Locale.ROOT) }
                .getOrDefault("")
            return when {
                path.endsWith(".js") || path.endsWith(".mjs") -> SCRIPT
                path.endsWith(".css") -> STYLESHEET
                path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                    path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".svg") ||
                    path.endsWith(".avif") || path.endsWith(".ico") -> IMAGE
                path.endsWith(".woff") || path.endsWith(".woff2") || path.endsWith(".ttf") ||
                    path.endsWith(".otf") -> FONT
                path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".mp3") ||
                    path.endsWith(".m4a") || path.endsWith(".ogg") -> MEDIA
                else -> UNKNOWN
            }
        }

        fun fromFilterOption(value: String): AdBlockResourceType? =
            filterOptions[value.lowercase(Locale.ROOT)]
    }
}

private data class AdBlockNetworkRule(
    val id: Int,
    val hostSuffix: String?,
    val urlPattern: Regex?,
    val urlAnchor: String?,
    val includedTypes: Set<AdBlockResourceType>,
    val excludedTypes: Set<AdBlockResourceType>,
    val thirdPartyOnly: Boolean?,
    val includedDomains: Set<String>,
    val excludedDomains: Set<String>
) {
    fun matches(
        url: String,
        host: String,
        documentHost: String?,
        resourceType: AdBlockResourceType,
        thirdParty: Boolean
    ): Boolean {
        if (hostSuffix != null && !adBlockHostMatches(host, hostSuffix)) return false
        if (urlPattern != null && !urlPattern.containsMatchIn(url)) return false
        if (includedTypes.isNotEmpty() && resourceType !in includedTypes) return false
        if (resourceType in excludedTypes) return false
        if (thirdPartyOnly != null && thirdPartyOnly != thirdParty) return false
        if (includedDomains.isNotEmpty() &&
            (documentHost == null || includedDomains.none { hostMatches(documentHost, it) })
        ) return false
        if (documentHost != null && excludedDomains.any { hostMatches(documentHost, it) }) return false
        return true
    }

    companion object {
        private fun hostMatches(host: String, suffix: String): Boolean =
            host == suffix || host.endsWith(".$suffix")
    }
}

private data class AdBlockCosmeticRule(
    val includedDomains: Set<String>,
    val excludedDomains: Set<String>,
    val selector: String,
    val exception: Boolean
) {
    fun appliesTo(host: String): Boolean =
        (includedDomains.isEmpty() || includedDomains.any { adBlockHostMatches(host, it) }) &&
            excludedDomains.none { adBlockHostMatches(host, it) }
}

/**
 * A compiled filter snapshot. It supports the common EasyList/EasyPrivacy network
 * syntax and standard CSS element-hiding rules. Unsupported scriptlets and procedural
 * selectors are skipped rather than being injected into a page unsafely.
 */
internal class AdBlockRuleSet private constructor(
    private val blockedHostRules: Map<String, List<AdBlockNetworkRule>>,
    private val allowedHostRules: Map<String, List<AdBlockNetworkRule>>,
    private val blockedUrlRules: Map<Int, List<AdBlockNetworkRule>>,
    private val allowedUrlRules: Map<Int, List<AdBlockNetworkRule>>,
    private val universalCosmeticRules: List<AdBlockCosmeticRule>,
    private val cosmeticRulesByDomain: Map<String, List<AdBlockCosmeticRule>>,
    val ruleCount: Int
) {
    private val cosmeticCssCache = ConcurrentHashMap<String, String>()
    fun shouldBlock(
        rawUrl: String,
        documentUrl: String?,
        resourceType: AdBlockResourceType = AdBlockResourceType.UNKNOWN
    ): Boolean {
        // Inline and local resources have no filterable host. Skip parsing large data URLs.
        if (rawUrl.length > MAX_FILTERABLE_URL_LENGTH ||
            rawUrl.startsWith("data:", ignoreCase = true) ||
            rawUrl.startsWith("blob:", ignoreCase = true) ||
            rawUrl.startsWith("about:", ignoreCase = true)
        ) return false
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')?.removePrefix("www.")
            ?.takeIf { it.isNotBlank() } ?: return false
        val documentHost = documentUrl
            ?.let { runCatching { URI(it).host }.getOrNull() }
            ?.lowercase(Locale.ROOT)?.trimEnd('.')?.removePrefix("www.")
            ?.takeIf { it.isNotBlank() }
        val thirdParty = documentHost == null ||
            registrableDomain(host) != registrableDomain(documentHost)

        if (matchesHostRules(allowedHostRules, host, rawUrl, documentHost, resourceType, thirdParty) ||
            matchesUrlRules(allowedUrlRules, rawUrl, host, documentHost, resourceType, thirdParty)
        ) return false

        return matchesHostRules(blockedHostRules, host, rawUrl, documentHost, resourceType, thirdParty) ||
            matchesUrlRules(blockedUrlRules, rawUrl, host, documentHost, resourceType, thirdParty)
    }

    fun cosmeticCssForPage(rawUrl: String?): String {
        val host = rawUrl?.let { runCatching { URI(it).host }.getOrNull() }
            ?.lowercase(Locale.ROOT)?.trimEnd('.')?.removePrefix("www.")
            ?.takeIf { it.isNotBlank() } ?: return ""
        cosmeticCssCache[host]?.let { return it }

        // Only inspect rules attached to this host or one of its parent domains.
        // Domain-excluded rules are checked again below before they can be applied.
        val candidates = LinkedHashSet<AdBlockCosmeticRule>(universalCosmeticRules)
        var suffixStart = 0
        while (suffixStart < host.length) {
            cosmeticRulesByDomain[host.substring(suffixStart)]?.let(candidates::addAll)
            val nextDot = host.indexOf('.', suffixStart)
            if (nextDot < 0) break
            suffixStart = nextDot + 1
        }

        val applicable = ArrayList<AdBlockCosmeticRule>(candidates.size)
        for (rule in candidates) {
            if (rule.appliesTo(host)) applicable.add(rule)
        }
        val css = if (applicable.isEmpty()) {
            ""
        } else {
            val exceptions = applicable.asSequence()
                .filter { it.exception }
                .map { it.selector }
                .toSet()
            val selectors = applicable.asSequence()
                .filterNot { it.exception || it.selector in exceptions }
                .map { it.selector }
                .distinct()
                .take(MAX_COSMETIC_SELECTORS)
                .toList()
            if (selectors.isEmpty()) "" else selectors.joinToString(",\n") + "{display:none!important;}"
        }
        if (cosmeticCssCache.size < MAX_COSMETIC_CSS_CACHE_ENTRIES) {
            cosmeticCssCache.putIfAbsent(host, css)
        }
        return css
    }

    private fun matchesHostRules(
        index: Map<String, List<AdBlockNetworkRule>>,
        host: String,
        url: String,
        documentHost: String?,
        resourceType: AdBlockResourceType,
        thirdParty: Boolean
    ): Boolean {
        if (index.isEmpty()) return false
        var end = 0
        while (end < host.length) {
            val suffix = host.substring(end)
            val rules = index[suffix]
            if (rules != null && rules.any { it.matches(url, host, documentHost, resourceType, thirdParty) }) return true
            val dot = host.indexOf('.', end)
            if (dot < 0) break
            end = dot + 1
        }
        return false
    }

    private fun matchesUrlRules(
        index: Map<Int, List<AdBlockNetworkRule>>,
        url: String,
        host: String,
        documentHost: String?,
        resourceType: AdBlockResourceType,
        thirdParty: Boolean
    ): Boolean {
        if (url.length < 3 || index.isEmpty()) return false
        val normalized = url.lowercase(Locale.ROOT)
        var seen: HashSet<Int>? = null
        val lastOffset = normalized.length - 3
        for (offset in 0..lastOffset) {
            val key = (normalized[offset].code shl 16) or
                (normalized[offset + 1].code shl 8) or
                normalized[offset + 2].code
            val candidates = index[key] ?: continue
            if (candidates.size == 1) {
                val rule = candidates[0]
                if (rule.matches(url, host, documentHost, resourceType, thirdParty)) return true
            } else {
                val seenSet = seen ?: HashSet<Int>().also { seen = it }
                for (rule in candidates) {
                    if (seenSet.add(rule.id) && rule.matches(url, host, documentHost, resourceType, thirdParty)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    companion object {
        private val builtInHosts = setOf(
            "google-analytics.com",
            "googletagmanager.com",
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "adnxs.com",
            "amazon-adsystem.com",
            "criteo.com",
            "criteo.net",
            "taboola.com",
            "outbrain.com",
            "connect.facebook.net",
            "analytics.tiktok.com",
            "clarity.ms",
            "bat.bing.com",
            "hotjar.com",
            "segment.io",
            "segment.com",
            "mixpanel.com",
            "amplitude.com",
            "scorecardresearch.com",
            "quantserve.com",
            "adsrvr.org",
            "rubiconproject.com",
            "pubmatic.com",
            "openx.net",
            "adform.net",
            "adroll.com",
            "moatads.com",
            "smartadserver.com",
            "serving-sys.com",
            "yieldmo.com",
            "33across.com",
            "media.net"
        )

        fun builtInOnly(): AdBlockRuleSet =
            fromFilterLists(emptyList())

        fun fromFilterLists(filterLists: List<String>): AdBlockRuleSet =
            fromFilterLineSources(filterLists.map { it.lineSequence() })

        internal fun fromFilterListFiles(filterListFiles: List<File>): AdBlockRuleSet =
            fromFilterLineSources(filterListFiles.map(::fileLines))

        private fun fileLines(file: File): Sequence<String> = sequence {
            val reader = file.bufferedReader(Charsets.UTF_8)
            try {
                while (true) {
                    val line = reader.readLine() ?: break
                    yield(line)
                }
            } finally {
                reader.close()
            }
        }

        private fun fromFilterLineSources(filterLists: List<Sequence<String>>): AdBlockRuleSet {
            val blockedHosts = LinkedHashMap<String, MutableList<AdBlockNetworkRule>>()
            val allowedHosts = LinkedHashMap<String, MutableList<AdBlockNetworkRule>>()
            val blockedUrls = LinkedHashMap<Int, MutableList<AdBlockNetworkRule>>()
            val allowedUrls = LinkedHashMap<Int, MutableList<AdBlockNetworkRule>>()
            val universalCosmeticRules = mutableListOf<AdBlockCosmeticRule>()
            val cosmeticRulesByDomain = LinkedHashMap<String, MutableList<AdBlockCosmeticRule>>()
            var nextId = 0
            var parsedCount = 0
            var parsedNetworkCount = 0
            var parsedUrlRuleCount = 0
            var parsedCosmeticCount = 0

            fun add(rule: AdBlockNetworkRule, exception: Boolean) {
                if (parsedNetworkCount >= MAX_COMPILED_NETWORK_RULES) return
                val host = rule.hostSuffix
                if (host != null && rule.urlPattern == null) {
                    val target = if (exception) allowedHosts else blockedHosts
                    target.getOrPut(host) { mutableListOf() }.add(rule)
                } else {
                    val pattern = rule.urlPattern ?: return
                    val anchor = rule.urlAnchor.orEmpty()
                    if (anchor.length != 3) return
                    val target = if (exception) allowedUrls else blockedUrls
                    val key = (anchor[0].code shl 16) or (anchor[1].code shl 8) or anchor[2].code
                    target.getOrPut(key) { mutableListOf() }.add(rule)
                }
                parsedNetworkCount++
                parsedCount++
            }

            builtInHosts.forEach { host ->
                val rule = AdBlockNetworkRule(
                    id = nextId++,
                    hostSuffix = host,
                    urlPattern = null,
                    urlAnchor = null,
                    includedTypes = emptySet(),
                    excludedTypes = emptySet(),
                    thirdPartyOnly = null,
                    includedDomains = emptySet(),
                    excludedDomains = emptySet()
                )
                blockedHosts.getOrPut(host) { mutableListOf() }.add(rule)
                parsedNetworkCount++
                parsedCount++
            }

            filterLists.forEach { listLines ->
                listLines.forEach { rawLine ->
                    if (rawLine.length > MAX_FILTER_LINE_LENGTH) return@forEach
                    val line = rawLine.trim()
                    if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return@forEach
                    val cosmeticExceptionAt = line.indexOf("#@#")
                    val cosmeticHideAt = line.indexOf("##")
                    val cosmeticAt = when {
                        cosmeticExceptionAt >= 0 -> cosmeticExceptionAt
                        cosmeticHideAt >= 0 -> cosmeticHideAt
                        else -> -1
                    }
                    if (cosmeticAt >= 0) {
                        val exception = cosmeticExceptionAt >= 0
                        val markerLength = if (exception) 3 else 2
                        val domainPart = line.substring(0, cosmeticAt).trim()
                        val selector = line.substring(cosmeticAt + markerLength).trim()
                        val domainCount = if (domainPart.isEmpty()) 0 else domainPart.count { it == ',' } + 1
                        if (parsedCosmeticCount < MAX_COMPILED_COSMETIC_RULES &&
                            domainCount <= MAX_FILTER_DOMAINS_PER_RULE &&
                            isSafeCosmeticSelector(selector)
                        ) {
                            val includes = linkedSetOf<String>()
                            val excludes = linkedSetOf<String>()
                            var valid = true
                            if (domainPart.isNotEmpty()) {
                                domainPart.split(',').forEach { rawDomain ->
                                    val excluded = rawDomain.startsWith("~")
                                    val domain = rawDomain.removePrefix("~").lowercase(Locale.ROOT).trim('.')
                                    if (!isValidFilterHost(domain)) {
                                        valid = false
                                    } else if (excluded) {
                                        excludes.add(domain)
                                    } else {
                                        includes.add(domain)
                                    }
                                }
                            }
                            if (valid) {
                                val rule = AdBlockCosmeticRule(includes, excludes, selector, exception)
                                if (includes.isEmpty()) {
                                    universalCosmeticRules.add(rule)
                                } else {
                                    includes.forEach { domain ->
                                        cosmeticRulesByDomain.getOrPut(domain) { mutableListOf() }.add(rule)
                                    }
                                }
                                parsedCount++
                                parsedCosmeticCount++
                            }
                        }
                        return@forEach
                    }
                    if (line.contains("#?#") || line.startsWith("#")) return@forEach
                    if (parsedNetworkCount >= MAX_COMPILED_NETWORK_RULES) return@forEach

                    val hostFileEntry = HOSTS_LINE.matchEntire(line)
                    if (hostFileEntry != null) {
                        val host = hostFileEntry.groupValues[1].lowercase(Locale.ROOT).trimEnd('.')
                        if (isValidFilterHost(host)) {
                            add(
                                AdBlockNetworkRule(
                                    id = nextId++, hostSuffix = host, urlPattern = null, urlAnchor = null,
                                    includedTypes = emptySet(), excludedTypes = emptySet(),
                                    thirdPartyOnly = null, includedDomains = emptySet(),
                                    excludedDomains = emptySet()
                                ),
                                exception = false
                            )
                        }
                        return@forEach
                    }

                    val exception = line.startsWith("@@")
                    val body = if (exception) line.removePrefix("@@") else line
                    val optionStart = body.indexOf('$')
                    val pattern = if (optionStart >= 0) body.substring(0, optionStart) else body
                    val optionValues = if (optionStart >= 0) {
                        val optionText = body.substring(optionStart + 1)
                        if (optionText.length > MAX_FILTER_OPTIONS_LENGTH ||
                            optionText.count { it == ',' } + 1 > MAX_FILTER_OPTIONS
                        ) return@forEach
                        optionText.split(',').map { it.trim().lowercase(Locale.ROOT) }
                    } else emptyList()
                    if (pattern.length > MAX_FILTER_LINE_LENGTH ||
                        pattern.isBlank() || pattern.startsWith("/") && pattern.length < 5
                    ) return@forEach

                    val options = parseOptions(optionValues) ?: return@forEach
                    val hostSuffix = parseHostAnchor(pattern)
                    val urlPattern = when {
                        hostSuffix != null && isHostOnlyAnchor(pattern, hostSuffix) -> null
                        else -> {
                            if (parsedUrlRuleCount >= MAX_COMPILED_URL_RULES) return@forEach
                            compileAbpPattern(pattern, "match-case" in optionValues) ?: return@forEach
                        }
                    }
                    if (hostSuffix == null && urlPattern == null) return@forEach
                    if (urlPattern != null) parsedUrlRuleCount++
                    add(
                        AdBlockNetworkRule(
                            id = nextId++,
                            hostSuffix = hostSuffix,
                            urlPattern = urlPattern,
                            urlAnchor = if (urlPattern != null) longestLiteralAnchor(pattern) else null,
                            includedTypes = options.includedTypes,
                            excludedTypes = options.excludedTypes,
                            thirdPartyOnly = options.thirdPartyOnly,
                            includedDomains = options.includedDomains,
                            excludedDomains = options.excludedDomains
                        ),
                        exception
                    )
                }
            }

            return AdBlockRuleSet(
                blockedHostRules = blockedHosts.mapValues { it.value.toList() },
                allowedHostRules = allowedHosts.mapValues { it.value.toList() },
                blockedUrlRules = blockedUrls.mapValues { it.value.toList() },
                allowedUrlRules = allowedUrls.mapValues { it.value.toList() },
                universalCosmeticRules = universalCosmeticRules.toList(),
                cosmeticRulesByDomain = cosmeticRulesByDomain.mapValues { it.value.toList() },
                ruleCount = parsedCount
            )
        }

        private data class ParsedOptions(
            val includedTypes: Set<AdBlockResourceType>,
            val excludedTypes: Set<AdBlockResourceType>,
            val thirdPartyOnly: Boolean?,
            val includedDomains: Set<String>,
            val excludedDomains: Set<String>
        )

        private const val MAX_FILTERABLE_URL_LENGTH = 8_192
        private const val MAX_COSMETIC_SELECTORS = 350
        private const val MAX_COSMETIC_CSS_CACHE_ENTRIES = 256
        private const val MAX_FILTER_LINE_LENGTH = 2_048
        private const val MAX_FILTER_OPTIONS_LENGTH = 4_096
        private const val MAX_FILTER_OPTIONS = 32
        private const val MAX_FILTER_DOMAINS_PER_RULE = 64
        private const val MAX_COMPILED_NETWORK_RULES = 120_000
        private const val MAX_COMPILED_URL_RULES = 45_000
        private const val MAX_COMPILED_COSMETIC_RULES = 15_000
        private val HOSTS_LINE = Regex("""^(?:0\.0\.0\.0|127\.0\.0\.1|::1)\s+([A-Za-z0-9.-]+)(?:\s+.*)?$""")
        private val VALID_HOST = Regex("""^(?=.{1,253}$)[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+$""")
        private val MULTI_LABEL_SUFFIXES = setOf(
            "co.uk", "org.uk", "gov.uk", "ac.uk", "com.au", "net.au", "org.au",
            "com.ng", "org.ng", "net.ng", "gov.ng", "edu.ng", "co.za", "com.br",
            "com.mx", "co.jp", "com.sg", "co.nz", "com.in", "co.in", "com.tr"
        )
        private val resourceOptionNames = setOf(
            "document", "image", "script", "stylesheet", "font", "media",
            "subdocument", "xmlhttprequest", "ping", "websocket", "webrtc",
            "object", "object-subrequest", "other"
        )
        private val allowedOptionNames = setOf("third-party", "~third-party", "match-case", "important")

        private fun isValidFilterHost(host: String): Boolean = VALID_HOST.matches(host)

        private fun isSafeCosmeticSelector(selector: String): Boolean =
            selector.isNotBlank() &&
                selector.length <= 512 &&
                !selector.contains(":style(", ignoreCase = true) &&
                !selector.contains(":-abp-", ignoreCase = true) &&
                selector.none { Character.isISOControl(it) || it in charArrayOf('{', '}', ';') }

        private fun parseOptions(values: List<String>): ParsedOptions? {
            if (values.isEmpty()) {
                return ParsedOptions(emptySet(), emptySet(), null, emptySet(), emptySet())
            }
            if (values.size > MAX_FILTER_OPTIONS) return null

            var includedTypes: MutableSet<AdBlockResourceType>? = null
            var excludedTypes: MutableSet<AdBlockResourceType>? = null
            var includedDomains: MutableSet<String>? = null
            var excludedDomains: MutableSet<String>? = null
            var thirdPartyOnly: Boolean? = null

            for (value in values) {
                when {
                    value.isBlank() -> return null
                    value == "third-party" -> thirdPartyOnly = true
                    value == "~third-party" -> thirdPartyOnly = false
                    value.startsWith("domain=") -> {
                        val domainText = value.removePrefix("domain=")
                        if (domainText.isEmpty() ||
                            domainText.count { it == '|' } + 1 > MAX_FILTER_DOMAINS_PER_RULE
                        ) return null
                        domainText.split('|').forEach { rawDomain ->
                            val excluded = rawDomain.startsWith("~")
                            val domain = rawDomain.removePrefix("~").lowercase(Locale.ROOT).trim('.')
                            if (!isValidFilterHost(domain)) return null
                            if (excluded) {
                                (excludedDomains ?: linkedSetOf<String>().also { excludedDomains = it }).add(domain)
                            } else {
                                (includedDomains ?: linkedSetOf<String>().also { includedDomains = it }).add(domain)
                            }
                        }
                    }
                    value in resourceOptionNames -> {
                        val type = AdBlockResourceType.fromFilterOption(value) ?: return null
                        (includedTypes ?: linkedSetOf<AdBlockResourceType>().also { includedTypes = it }).add(type)
                    }
                    value.startsWith("~") && value.removePrefix("~") in resourceOptionNames -> {
                        val type = AdBlockResourceType.fromFilterOption(value.removePrefix("~")) ?: return null
                        (excludedTypes ?: linkedSetOf<AdBlockResourceType>().also { excludedTypes = it }).add(type)
                    }
                    value in allowedOptionNames -> Unit
                    value == "badfilter" -> return null
                    else -> return null
                }
            }
            return ParsedOptions(
                includedTypes ?: emptySet(),
                excludedTypes ?: emptySet(),
                thirdPartyOnly,
                includedDomains ?: emptySet(),
                excludedDomains ?: emptySet()
            )
        }

        private fun parseHostAnchor(pattern: String): String? {
            if (!pattern.startsWith("||")) return null
            val raw = pattern.removePrefix("||")
            val end = raw.indexOfFirst { it in charArrayOf('^', '/', '*', '?', '|') }
            val candidate = (if (end < 0) raw else raw.substring(0, end))
                .removePrefix("*.")
                .lowercase(Locale.ROOT)
                .trimEnd('.')
            return candidate.takeIf(::isValidFilterHost)
        }

        private fun isHostOnlyAnchor(pattern: String, host: String): Boolean {
            if (!pattern.startsWith("||")) return false
            val rawHost = pattern.removePrefix("||").removePrefix("*.")
            val suffix = rawHost.removePrefix(host)
            return suffix.isEmpty() || suffix == "^"
        }

        private fun compileAbpPattern(pattern: String, caseSensitive: Boolean): Regex? {
            if (pattern.length > 512) return null
            val output = StringBuilder()
            var rest = pattern
            when {
                rest.startsWith("||") -> {
                    rest = rest.removePrefix("||")
                    val end = rest.indexOfFirst { it in charArrayOf('^', '/', '*', '?', '|') }
                    val host = (if (end < 0) rest else rest.substring(0, end)).removePrefix("*.")
                    if (!isValidFilterHost(host)) return null
                    output.append("^[a-zA-Z][a-zA-Z0-9+.-]*://(?:[^/?#]*\\.)?")
                    output.append(Regex.escape(host))
                    output.append("(?:[^A-Za-z0-9_.%-]|$)")
                    val hostDelimiter = if (end < 0) '\u0000' else rest[end]
                    rest = if (end < 0) "" else rest.substring(end + 1)
                    val nextIsUrlDelimiter = rest.firstOrNull()?.let {
                        it == '/' || it == '?' || it == '#'
                    } == true
                    if (hostDelimiter == '^' && nextIsUrlDelimiter) {
                        rest = rest.drop(1)
                    }
                }
                rest.startsWith("|") -> {
                    output.append('^')
                    rest = rest.removePrefix("|")
                }
                else -> output.append(".*")
            }

            val endAnchored = rest.endsWith("|")
            if (endAnchored) rest = rest.dropLast(1)
            rest.forEach { char ->
                when (char) {
                    '*' -> output.append(".*")
                    '^' -> output.append("(?:[^A-Za-z0-9_.%-]|$)")
                    else -> output.append(Regex.escape(char.toString()))
                }
            }
            if (!endAnchored) output.append(".*")
            return runCatching {
                Regex(output.toString(), if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            }.getOrNull()
        }

        private fun longestLiteralAnchor(regexPattern: String): String {
            val runs = Regex("[A-Za-z0-9.-]{3,}").findAll(regexPattern).map { it.value }
            return runs.maxByOrNull { it.length }?.take(3)?.lowercase(Locale.ROOT).orEmpty()
        }

        private val registrableDomainCache = ConcurrentHashMap<String, String>()
        private fun registrableDomain(host: String): String {
            registrableDomainCache[host]?.let { return it }
            val labels = host.split('.').filter { it.isNotBlank() }
            val result = if (labels.size <= 2) host else {
                val suffix = labels.takeLast(2).joinToString(".")
                val labelCount = if (suffix in MULTI_LABEL_SUFFIXES) 3 else 2
                labels.takeLast(labelCount.coerceAtMost(labels.size)).joinToString(".")
            }
            if (registrableDomainCache.size < 4096) registrableDomainCache.putIfAbsent(host, result)
            return result
        }

        private fun hostMatches(host: String, suffix: String): Boolean =
            host == suffix || host.endsWith(".$suffix")
    }
}

internal data class AdBlockRefreshResult(
    val rules: AdBlockRuleSet,
    val updatedAt: Long
)

/**
 * Stores first-party EasyList and EasyPrivacy subscriptions in app-private storage.
 * Lists are downloaded over HTTPS, size-limited and replaced only after both files
 * validate, so a failed update never deletes the last usable snapshot.
 */
internal class AdBlockFilterRepository(private val filesDir: File) {
    private val directory = File(filesDir, "mila_adblock_filters")
    private val easyListFile = File(directory, "easylist.txt")
    private val easyPrivacyFile = File(directory, "easyprivacy.txt")
    private val timestampFile = File(directory, "updated_at")

    val updatedAt: Long
        get() = timestampFile.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() ?: 0L

    fun loadCachedRules(): AdBlockRuleSet {
        val files = listOf(easyListFile, easyPrivacyFile).filter(::isValidFilterList)
        return AdBlockRuleSet.fromFilterListFiles(files)
    }

    fun needsRefresh(now: Long = System.currentTimeMillis()): Boolean =
        updatedAt <= 0L || now - updatedAt >= REFRESH_INTERVAL_MS ||
            !isValidFilterList(easyListFile) || !isValidFilterList(easyPrivacyFile)

    fun refresh(now: Long = System.currentTimeMillis()): AdBlockRefreshResult {
        directory.mkdirs()
        val easyListDownload = File(directory, "easylist.txt.download")
        val easyPrivacyDownload = File(directory, "easyprivacy.txt.download")
        try {
            downloadFilterList(EASYLIST_URL, easyListDownload)
            downloadFilterList(EASYPRIVACY_URL, easyPrivacyDownload)
            if (!isValidFilterList(easyListDownload) || !isValidFilterList(easyPrivacyDownload)) {
                throw IOException("Downloaded filter lists did not pass validation")
            }

            val newRules = AdBlockRuleSet.fromFilterListFiles(listOf(easyListDownload, easyPrivacyDownload))
            if (newRules.ruleCount < MINIMUM_COMPILED_RULES) {
                throw IOException("The downloaded filter lists contained too few usable network rules")
            }

            replaceFile(easyListFile, easyListDownload)
            replaceFile(easyPrivacyFile, easyPrivacyDownload)
            replaceFile(timestampFile, now.toString().toByteArray(Charsets.UTF_8))
            return AdBlockRefreshResult(newRules, now)
        } finally {
            easyListDownload.delete()
            easyPrivacyDownload.delete()
        }
    }

    private fun downloadFilterList(source: String, destination: File) {
        val connection = URL(source).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.connectTimeout = CONNECTION_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "MilaBrowse/0.52 (Android)")
        connection.setRequestProperty("Accept", "text/plain")
        destination.parentFile?.mkdirs()
        destination.delete()
        try {
            val response = connection.responseCode
            if (response !in 200..299 || !connection.url.protocol.equals("https", true)) {
                throw IOException("Filter list server returned HTTP $response")
            }
            if (connection.contentLengthLong > MAXIMUM_LIST_BYTES) {
                throw IOException("Filter list exceeded the safe download limit")
            }
            FileOutputStream(destination).use { output ->
                var total = 0L
                BufferedInputStream(connection.inputStream).use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAXIMUM_LIST_BYTES) {
                            throw IOException("Filter list exceeded the safe download limit")
                        }
                        output.write(buffer, 0, read)
                    }
                }
                output.fd.sync()
                if (total < MINIMUM_LIST_BYTES) {
                    throw IOException("Filter list was too small to be valid")
                }
            }
        } catch (exception: Exception) {
            destination.delete()
            throw exception
        } finally {
            connection.disconnect()
        }
    }

    private fun isValidFilterList(file: File): Boolean {
        if (!file.isFile || file.length() !in MINIMUM_LIST_BYTES..MAXIMUM_LIST_BYTES) return false
        return runCatching {
            var hasSignature = false
            var hasHeaderLine = false
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                var index = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.contains("[Adblock Plus", ignoreCase = true) ||
                        line.contains("! Title:", ignoreCase = true)
                    ) hasSignature = true
                    if (index < 20 && (line.startsWith("!") || line.startsWith("["))) {
                        hasHeaderLine = true
                    }
                    index++
                    if (hasSignature && hasHeaderLine) break
                }
            }
            hasSignature && hasHeaderLine
        }.getOrDefault(false)
    }

    private fun replaceFile(target: File, bytes: ByteArray) {
        val temporary = File(directory, target.name + ".new")
        FileOutputStream(temporary).use { stream ->
            stream.write(bytes)
            stream.fd.sync()
        }
        replaceFile(target, temporary)
    }

    private fun replaceFile(target: File, stagedFile: File) {
        val backup = File(directory, target.name + ".bak")
        backup.delete()
        if (target.exists() && !target.renameTo(backup)) {
            stagedFile.delete()
            throw IOException("Couldn't stage the previous filter list")
        }
        if (!stagedFile.renameTo(target)) {
            backup.takeIf { it.exists() }?.renameTo(target)
            stagedFile.delete()
            throw IOException("Couldn't save the updated filter list")
        }
        backup.delete()
    }

    companion object {
        const val EASYLIST_URL = "https://easylist.to/easylist/easylist.txt"
        const val EASYPRIVACY_URL = "https://easylist.to/easylist/easyprivacy.txt"
        const val REFRESH_INTERVAL_MS = 4L * 24L * 60L * 60L * 1000L
        private const val CONNECTION_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 25_000
        private const val MINIMUM_LIST_BYTES = 2_000L
        private const val MAXIMUM_LIST_BYTES = 12L * 1024L * 1024L
        private const val MINIMUM_COMPILED_RULES = 500
    }
}
