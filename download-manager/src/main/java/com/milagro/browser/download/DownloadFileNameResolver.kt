package com.milagro.browser.download

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

private val mimeExtensions = mapOf(
    "application/pdf" to "pdf", "application/zip" to "zip", "application/gzip" to "gz",
    "application/x-7z-compressed" to "7z", "application/x-rar-compressed" to "rar",
    "application/vnd.rar" to "rar", "application/x-tar" to "tar", "application/x-bzip2" to "bz2",
    "application/x-iso9660-image" to "iso", "application/vnd.android.package-archive" to "apk",
    "application/msword" to "doc",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
    "application/vnd.ms-excel" to "xls",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
    "application/vnd.ms-powerpoint" to "ppt",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
    "application/json" to "json", "application/ld+json" to "json", "application/xml" to "xml",
    "text/xml" to "xml", "application/javascript" to "js", "text/javascript" to "js",
    "application/wasm" to "wasm", "application/epub+zip" to "epub", "application/sql" to "sql",
    "text/plain" to "txt", "text/html" to "html", "text/css" to "css", "text/csv" to "csv",
    "text/markdown" to "md", "text/calendar" to "ics",
    "image/png" to "png", "image/jpeg" to "jpg", "image/gif" to "gif", "image/webp" to "webp",
    "image/svg+xml" to "svg", "image/avif" to "avif", "image/bmp" to "bmp", "image/heic" to "heic",
    "audio/mpeg" to "mp3", "audio/wav" to "wav", "audio/ogg" to "ogg", "audio/mp4" to "m4a",
    "audio/aac" to "aac", "video/mp4" to "mp4", "video/webm" to "webm",
    "video/x-matroska" to "mkv", "video/quicktime" to "mov", "video/3gpp" to "3gp"
)
private val genericExtensions = setOf("bin", "dat", "download")

fun downloadFileNameFromDisposition(disposition: String?, fallbackName: String?): String? {
    if (disposition.isNullOrBlank()) return fallbackName?.takeIf { it.isNotBlank() }
    val extended = Regex("""(?i)(?:^|;)\s*filename\*\s*=\s*([^;]+)""")
        .find(disposition)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
    if (!extended.isNullOrBlank()) {
        val encoded = extended.substringAfter("''", extended)
        decodeFilename(encoded)?.takeIf { it.isNotBlank() }?.let { return it }
    }
    val quoted = Regex("""(?i)(?:^|;)\s*filename\s*=\s*"([^"]*)"""")
        .find(disposition)?.groupValues?.getOrNull(1)?.trim()
    val bare = Regex("""(?i)(?:^|;)\s*filename\s*=\s*([^;]+)""")
        .find(disposition)?.groupValues?.getOrNull(1)?.trim()?.trim('"', '\'')
    return (quoted ?: bare)?.takeIf { it.isNotBlank() } ?: fallbackName
}

fun safeDownloadFileName(rawName: String?): String {
    val leaf = rawName.orEmpty().replace('\\', '/').substringAfterLast('/')
    val sanitized = buildString {
        leaf.forEach { character ->
            when {
                character.isLetterOrDigit() -> append(character)
                character.isWhitespace() -> append(' ')
                character in "._ -()[]{}" -> append(character)
                character.code in 0x0300..0x036F -> append(character)
                character.isISOControl() -> Unit
                else -> append('_')
            }
        }
    }.replace(Regex("\\s+"), " ").trim().trim('.', ' ')
    return limitFileName(sanitized.ifBlank { "download" }, 180)
}

fun resolveDownloadFileName(url: String?, disposition: String?, mimeType: String?): String {
    val headerName = downloadFileNameFromDisposition(disposition, null)
    val urlName = fileNameFromUrl(url)
    val safe = safeDownloadFileName(headerName ?: urlName ?: "download")
    val extension = mimeExtensions[normalizeMimeType(mimeType)] ?: return safe
    val existingExtension = safe.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val hasExtension = safe.lastIndexOf('.') > 0 && existingExtension.isNotBlank()
    if (hasExtension && existingExtension !in genericExtensions) return safe
    val stem = if (hasExtension) safe.substringBeforeLast('.') else safe
    return limitFileName("$stem.$extension", 180)
}

private fun normalizeMimeType(value: String?): String =
    value.orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)

private fun fileNameFromUrl(value: String?): String? {
    if (value.isNullOrBlank()) return null
    val path = runCatching { URI(value).rawPath }.getOrNull()
        ?: value.substringBefore('#').substringBefore('?').substringAfter("://", value)
    val segment = path.substringAfterLast('/').takeIf { it.isNotBlank() } ?: return null
    return decodeFilename(segment)?.takeIf { it.isNotBlank() }
}

private fun decodeFilename(value: String): String? = runCatching {
    URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())
}.getOrNull() ?: value

private fun limitFileName(value: String, maximumLength: Int): String {
    if (value.length <= maximumLength) return value
    val dot = value.lastIndexOf('.')
    val extension = if (dot > 0) value.substring(dot) else ""
    val stem = if (extension.isNotEmpty()) value.substring(0, dot) else value
    return stem.take((maximumLength - extension.length).coerceAtLeast(1)) + extension
}
