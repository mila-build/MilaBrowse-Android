package com.milagro.browser

internal typealias ProfileDownloadEngine = com.milagro.browser.download.AdvancedDownloadManager

internal const val MILA_DOWNLOAD_MAX_PARALLEL_PARTS =
    com.milagro.browser.download.MILA_DOWNLOAD_MAX_PARALLEL_PARTS
internal const val MILA_DOWNLOAD_TARGET_PART_BYTES =
    com.milagro.browser.download.MILA_DOWNLOAD_TARGET_PART_BYTES

internal fun milaDownloadParallelPartCount(contentLength: Long): Int =
    com.milagro.browser.download.milaDownloadParallelPartCount(contentLength)
