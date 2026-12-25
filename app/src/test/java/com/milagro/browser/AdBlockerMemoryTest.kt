package com.milagro.browser

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerMemoryTest {
    @Test
    fun streamedCacheCompilationMatchesInMemoryFilterCompilation() {
        val easyList = """
            ! Title: Mila test EasyList
            [Adblock Plus 2.0]
            ||ads.example.com^
            @@||allowed.ads.example.com^
            ||tracker.example.net^$script,third-party
            example.com##.sponsored
        """.trimIndent()
        val easyPrivacy = """
            ! Title: Mila test EasyPrivacy
            [Adblock Plus 2.0]
            ||privacy.example.org^
            @@||trusted.example.org^$domain=publisher.example
        """.trimIndent()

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
        assertTrue(rules.shouldBlock("https://ad0.example.test/banner"))
        assertTrue(rules.shouldBlock("https://ad11999.example.test/banner"))
        assertFalse(rules.shouldBlock("https://content.example.test/article"))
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
        assertTrue(rules.shouldBlock("https://kept.example.test/banner"))
        assertFalse(rules.shouldBlock("https://options.example.test/banner"))
        assertFalse(rules.shouldBlock("https://domains.example.test/banner"))
    }

    @Test
    fun repositoryLoadsValidCacheFilesAndIgnoresInvalidCachedList() {
        val temp = createTempDirectory("mila-adblock-cache-test")
        val directory = File(temp, "mila_adblock_filters").apply { mkdirs() }
        try {
            File(directory, "easylist.txt").writeText(
                """
                    ! Title: Cached EasyList
                    [Adblock Plus 2.0]
                    ||cached-ad.example.test^
                """.trimIndent()
            )
            File(directory, "easyprivacy.txt").writeText("This is not a valid filter list")
            val repository = AdBlockFilterRepository(temp)

            val rules = repository.loadCachedRules()

            assertTrue(rules.shouldBlock("https://cached-ad.example.test/ad.js"))
            assertFalse(rules.shouldBlock("https://not-listed.example.test/page"))
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun createTempDirectory(prefix: String): File =
        File(System.getProperty("java.io.tmpdir"), prefix + "-" + System.nanoTime()).apply {
            check(mkdirs()) { "Could not create temporary test directory: $absolutePath" }
        }
}
