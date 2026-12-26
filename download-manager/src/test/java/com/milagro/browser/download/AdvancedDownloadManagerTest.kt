package com.milagro.browser.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedDownloadManagerTest {
    @Test
    fun parallelPartSizingUsesTheSixtyFourKibTargetAndSixteenPartCeiling() {
        assertEquals(64L * 1024L, MILA_DOWNLOAD_TARGET_PART_BYTES)
        assertEquals(16, MILA_DOWNLOAD_MAX_PARALLEL_PARTS)
        assertEquals(5, AdvancedDownloadManager.DEFAULT_DOWNLOAD_CONCURRENCY)
        assertEquals(1, milaDownloadParallelPartCount(0L))
        assertEquals(1, milaDownloadParallelPartCount(MILA_DOWNLOAD_TARGET_PART_BYTES))
        assertEquals(2, milaDownloadParallelPartCount(MILA_DOWNLOAD_TARGET_PART_BYTES + 1L))
        assertEquals(16, milaDownloadParallelPartCount(Long.MAX_VALUE))
    }
    @Test
    fun downloadRecordsDefaultToTheMilaFetchQueue() {
        val record = DownloadRecord(
            id = 1L,
            title = "report.pdf",
            url = "https://example.test/report.pdf",
            status = "Queued"
        )
        assertEquals("fetch", record.source)
    }

    @Test
    fun progressIsBoundedAndUnknownLengthsStayIndeterminate() {
        assertEquals(50, downloadProgressPercent(50, 100))
        assertEquals(100, downloadProgressPercent(150, 100))
        assertEquals(0, downloadProgressPercent(-10, 100))
        assertEquals(null, downloadProgressPercent(10, -1))
        assertEquals(null, downloadProgressPercent(10, 0))
    }
    @Test
    fun displayNameHidesOnlyTheInternalStoragePrefix() {
        assertEquals("report.pdf", downloadDisplayName("abc123__report.pdf"))
        assertEquals("chosen.pdf", downloadDisplayName("abc123__report.pdf", "chosen.pdf"))
    }
}
class DownloadFileNameResolverTest {
    @Test
    fun rfc5987FilenamePreservesUnicodeAndSpaces() {
        assertEquals("café report.pdf", resolveDownloadFileName(
            "https://example.test/download",
            "attachment; filename*=UTF-8''caf%C3%A9%20report.pdf", "application/pdf"))
    }
    @Test
    fun quotedContentDispositionTakesPriorityOverUrl() {
        assertEquals("project notes.docx", resolveDownloadFileName(
            "https://example.test/files/123",
            """attachment; filename="project notes.docx"""",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
    }
    @Test
    fun encodedUrlPathProvidesTheFilenameWhenHeaderIsMissing() {
        assertEquals("monthly report.xlsx", resolveDownloadFileName(
            "https://example.test/files/monthly%20report.xlsx?token=1", null, null))
    }
    @Test
    fun knownMimeTypeAddsAnExtensionWhenTheServerProvidesNoFilenameExtension() {
        assertEquals("invoice.pdf", resolveDownloadFileName("https://example.test/invoice", null, "application/pdf"))
        assertEquals("photo.jpg", resolveDownloadFileName("https://example.test/photo", null, "image/jpeg; charset=binary"))
        assertEquals("notes.txt", resolveDownloadFileName(null, "attachment; filename=notes", "text/plain"))
    }
    @Test
    fun specificMimeTypeReplacesGenericBinExtension() {
        assertEquals("document.pdf", resolveDownloadFileName("https://example.test/document.bin", null, "application/pdf"))
    }
    @Test
    fun genericBinaryMimeDoesNotForceEveryUnknownDownloadToBin() {
        assertEquals("asset", resolveDownloadFileName("https://example.test/asset", null, "application/octet-stream"))
        assertEquals("opaque.dat", resolveDownloadFileName("https://example.test/opaque.dat", null, "application/octet-stream"))
    }
    @Test
    fun traversalIsReducedToASafeLeafName() {
        assertEquals("report.pdf", resolveDownloadFileName(
            null, """attachment; filename="../report.pdf"""", "application/pdf"))
        assertFalse(safeDownloadFileName("../../secret.txt").contains('/'))
    }
    @Test
    fun invalidControlCharactersAreReplacedWithoutCollapsingSeparators() {
        assertEquals("name___bad.pdf", safeDownloadFileName("name\r\n_bad.pdf"))
    }
    @Test
    fun explicitUsefulExtensionIsNotOverwritten() {
        assertEquals("report.custom", resolveDownloadFileName(
            "https://example.test/report.custom", null, "application/pdf"))
        assertTrue(safeDownloadFileName("résumé.txt").contains("é"))
    }
}
