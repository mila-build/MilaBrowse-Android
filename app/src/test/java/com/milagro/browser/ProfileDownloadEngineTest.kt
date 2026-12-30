package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileDownloadEngineTest {
    @Test
    fun parallelDownloadSizingKeepsTheExpectedPartSizeAndCeiling() {
        assertEquals(64L * 1024L, MILA_DOWNLOAD_TARGET_PART_BYTES)
        assertEquals(16, MILA_DOWNLOAD_MAX_PARALLEL_PARTS)
        assertEquals(5, ProfileDownloadEngine.DEFAULT_DOWNLOAD_CONCURRENCY)
    }

    @Test
    fun emptyAndNegativeLengthsUseOnePart() {
        assertEquals(1, milaDownloadParallelPartCount(0L))
        assertEquals(1, milaDownloadParallelPartCount(-1L))
        assertEquals(1, milaDownloadParallelPartCount(-MILA_DOWNLOAD_TARGET_PART_BYTES))
    }

    @Test
    fun filesAtOrBelowOneTargetSliceUseOnePart() {
        assertEquals(1, milaDownloadParallelPartCount(1L))
        assertEquals(1, milaDownloadParallelPartCount(MILA_DOWNLOAD_TARGET_PART_BYTES - 1L))
        assertEquals(1, milaDownloadParallelPartCount(MILA_DOWNLOAD_TARGET_PART_BYTES))
    }

    @Test
    fun crossingASliceBoundaryAddsExactlyOnePart() {
        assertEquals(2, milaDownloadParallelPartCount(MILA_DOWNLOAD_TARGET_PART_BYTES + 1L))
        assertEquals(3, milaDownloadParallelPartCount(2L * MILA_DOWNLOAD_TARGET_PART_BYTES + 1L))
    }

    @Test
    fun partCountScalesWithTheNumberOfTargetSlices() {
        assertEquals(4, milaDownloadParallelPartCount(4L * MILA_DOWNLOAD_TARGET_PART_BYTES))
        assertEquals(7, milaDownloadParallelPartCount(7L * MILA_DOWNLOAD_TARGET_PART_BYTES - 1L))
    }

    @Test
    fun partCountStopsAtTheParallelPartLimit() {
        val maximum = MILA_DOWNLOAD_MAX_PARALLEL_PARTS
        val atLimit = maximum.toLong() * MILA_DOWNLOAD_TARGET_PART_BYTES

        assertEquals(maximum, milaDownloadParallelPartCount(atLimit))
        assertEquals(maximum, milaDownloadParallelPartCount(atLimit + 1L))
        assertEquals(maximum, milaDownloadParallelPartCount(Long.MAX_VALUE))
    }
}
