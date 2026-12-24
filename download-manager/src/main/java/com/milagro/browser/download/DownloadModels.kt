package com.milagro.browser.download

data class DownloadRecord(
    val id: Long,
    val title: String,
    val url: String,
    val status: String,
    val profileId: String = "personal",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val mimeType: String? = null,
    val source: String = "system",
    val filePath: String? = null,
    val speedBytesPerSecond: Long = -1L,
    val etaMillis: Long = -1L,
    val errorMessage: String? = null
) {
    val progressPercent: Int?
        get() = downloadProgressPercent(downloadedBytes, totalBytes)
}

fun downloadProgressPercent(downloadedBytes: Long, totalBytes: Long): Int? {
    if (totalBytes <= 0L) return null
    return ((downloadedBytes.coerceAtLeast(0L).toDouble() / totalBytes.toDouble()) * 100.0)
        .toInt().coerceIn(0, 100)
}

fun downloadDisplayName(storedFileName: String, suppliedDisplayName: String? = null): String =
    suppliedDisplayName?.takeIf { it.isNotBlank() }
        ?: storedFileName.substringAfter("__", storedFileName)
