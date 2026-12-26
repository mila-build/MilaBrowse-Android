package com.milagro.browser

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerMemoryTest {
    @Test
    fun streamedCacheCompilationMatchesInMemoryFilterCompilation() {
        val easyList = buildString {
            appendLine("! Title: Mila test EasyList")
            appendLine("[Adblock Plus 2.0]")
            appendLine("||ads.example.com^")
            appendLine("@@||allowed.ads.example.com^")
            append("||tracker.example.net^").append('$').appendLine("script,third-party")
            appendLine("example.com##.sponsored")
        }
        val easyPrivacy = buildString {
            appendLine("! Title: Mila test EasyPrivacy")
            appendLine("[Adblock Plus 2.0]")
            appendLine("||privacy.example.org^")
            append("@@||trusted.example.org^").append('$').appendLine("domain=publisher.example")
        }

        val inMemory = AdBlockRuleSet.fromFilterLists(listOf(easyList, easyPrivacy))
        val temp = createTempDirectory("mila-adblock-stream-test")
        val cache = File(temp, "filters").apply { mkdirs() }
        try {
            val easyListFile = File(cache, "easylist.txt").apply { writeText(easyList) }
            val easyPrivacyFile = File(cache, "easyprivacy.txt").apply { writeText(easyPrivacy) }
            val streamed = AdBlockRuleSet.fromFilterListFiles(listOf(easyListFile, easyPrivacyFile))

            assertEquals(inMemory.ruleCount, streamed.ruleCount)
            assertEquals(
                inMemory.shouldBlock("https://ads.example.com/banner.js", null),
                streamed.shouldBlock("https://ads.example.com/banner.js", null)
            )
            assertEquals(
                inMemory.shouldBlock("https://allowed.ads.example.com/banner.js", null),
                streamed.shouldBlock("https://allowed.ads.example.com/banner.js", null)
            )
            assertEquals(
                inMemory.shouldBlock(
                    "https://tracker.example.net/collect",
                    "https://publisher.example/page",
                    AdBlockResourceType.SCRIPT
                ),
                streamed.shouldBlock(
                    "https://tracker.example.net/collect",
                    "https://publisher.example/page",
                    AdBlockResourceType.SCRIPT
                )
            )
            assertEquals(
                inMemory.cosmeticCssForPage("https://example.com/article"),
                streamed.cosmeticCssForPage("https://example.com/article")
            )
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun manyNoOptionRulesCompileWithoutRetainingPerRuleOptionSets() {
        val ruleCount = 12_000
        val list = buildString {
            appendLine("! Title: Large no-option filter list")
            repeat(ruleCount) { index ->
                append("||ad").append(index).appendLine(".example.test^")
            }
        }

        val rules = AdBlockRuleSet.fromFilterLists(listOf(list))
        val builtInCount = AdBlockRuleSet.builtInOnly().ruleCount

        assertEquals(builtInCount + ruleCount, rules.ruleCount)
        assertTrue(rules.shouldBlock("https://ad0.example.test/banner", null))
        assertTrue(rules.shouldBlock("https://ad11999.example.test/banner", null))
        assertFalse(rules.shouldBlock("https://content.example.test/article", null))
    }

    @Test
    fun oversizedLinesAndAbusiveOptionListsAreSkippedWithoutBreakingValidRules() {
        val tooManyOptions = (0..32).joinToString(",") { "script" }
        val tooManyDomains = (0..64).joinToString("|") { "d$it.example.test" }
        val oversizedPattern = "||" + "a".repeat(2_100) + ".example.test^"
        val list = buildString {
            appendLine("! Title: Bounded parser test")
            append("||options.example.test^").append('$').appendLine(tooManyOptions)
            append("||domains.example.test^").append('$').append("domain=").appendLine(tooManyDomains)
            appendLine(oversizedPattern)
            appendLine("||kept.example.test^")
        }

        val rules = AdBlockRuleSet.fromFilterLists(listOf(list))
        val builtInCount = AdBlockRuleSet.builtInOnly().ruleCount

        assertEquals(builtInCount + 1, rules.ruleCount)
        assertTrue(rules.shouldBlock("https://kept.example.test/banner", null))
        assertFalse(rules.shouldBlock("https://options.example.test/banner", null))
        assertFalse(rules.shouldBlock("https://domains.example.test/banner", null))
    }

    @Test
    fun repositoryLoadsValidCacheFilesAndIgnoresInvalidCachedList() {
        val temp = createTempDirectory("mila-adblock-cache-test")
        val directory = File(temp, "mila_adblock_filters").apply { mkdirs() }
        try {
            val validCache = buildString {
                appendLine("! Title: Cached EasyList")
                appendLine("[Adblock Plus 2.0]")
                repeat(100) { index ->
                    append("||cached-ad").append(index).appendLine(".example.test^")
                }
            }
            File(directory, "easylist.txt").writeText(validCache)
            File(directory, "easyprivacy.txt").writeText("This is not a valid filter list")
            val repository = AdBlockFilterRepository(temp)

            val rules = repository.loadCachedRules()

            assertTrue(rules.shouldBlock("https://cached-ad99.example.test/ad.js", null))
            assertFalse(rules.shouldBlock("https://not-listed.example.test/page", null))
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun cosmeticRulesUseDomainIndexAndPreserveExceptionsAndExclusions() {
        val list = buildString {
            appendLine("##.global-banner")
            appendLine("example.com##.site-banner")
            appendLine("news.example.com##.news-banner")
            appendLine("example.com#@#.site-banner")
            appendLine("example.com,~private.example.com##.publisher-banner")
            repeat(500) { index ->
                append("unrelated").append(index).appendLine(".test##.unrelated-banner")
            }
        }
        val rules = AdBlockRuleSet.fromFilterLists(listOf(list))

        val newsCss = rules.cosmeticCssForPage("https://news.example.com/article")
        assertTrue(newsCss.contains(".global-banner"))
        assertTrue(newsCss.contains(".news-banner"))
        assertTrue(newsCss.contains(".publisher-banner"))
        assertFalse(newsCss.contains(".site-banner"))
        assertFalse(newsCss.contains(".unrelated-banner"))
        assertEquals(newsCss, rules.cosmeticCssForPage("https://news.example.com/another-article"))

        val privateCss = rules.cosmeticCssForPage("https://private.example.com/account")
        assertTrue(privateCss.contains(".global-banner"))
        assertFalse(privateCss.contains(".publisher-banner"))
        assertFalse(privateCss.contains(".news-banner"))

        val unrelatedCss = rules.cosmeticCssForPage("https://unrelated-site.test/page")
        assertTrue(unrelatedCss.contains(".global-banner"))
        assertFalse(unrelatedCss.contains(".publisher-banner"))
    }

    private fun createTempDirectory(prefix: String): File =
        File(System.getProperty("java.io.tmpdir"), prefix + "-" + System.nanoTime()).apply {
            check(mkdirs()) { "Could not create temporary test directory: $absolutePath" }
        }
}
