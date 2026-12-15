package com.milagro.browser

import android.os.Bundle
import android.os.Parcel
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Stores bounded WebView navigation Bundles outside Activity savedInstanceState.
 *
 * Each tab owns one atomic file. This avoids the process-wide Binder saved-state
 * limit when many tabs are open and keeps profile tabs from sharing navigation files.
 */
internal class TabNavigationStateStore(
    private val directory: File,
    private val maxBytes: Int = DEFAULT_MAX_BYTES
) {
    init {
        require(maxBytes in 1024..MAX_ALLOWED_BYTES) { "Invalid navigation state size limit" }
    }

    fun save(tabId: String, state: Bundle): Boolean {
        val destination = fileFor(tabId) ?: return false
        val parcel = Parcel.obtain()
        val temporary = File(directory, "${destination.name}.${UUID.randomUUID()}.tmp")
        return try {
            parcel.writeBundle(state)
            val bytes = parcel.marshall()
            if (bytes.isEmpty() || bytes.size > maxBytes) {
                // Preserve the previous valid state when the new navigation list
                // exceeds the configured bound; URL restore remains available.
                temporary.delete()
                return false
            }
            if (!directory.exists() && !directory.mkdirs()) return false
            FileOutputStream(temporary).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            val backup = File(directory, "${destination.name}.backup")
            if (backup.exists()) backup.delete()
            val hadPreviousState = destination.exists()
            if (hadPreviousState && !destination.renameTo(backup)) {
                temporary.delete()
                return false
            }
            if (!temporary.renameTo(destination)) {
                temporary.delete()
                if (hadPreviousState) backup.renameTo(destination)
                false
            } else {
                backup.delete()
                true
            }
        } catch (_: Throwable) {
            temporary.delete()
            false
        } finally {
            parcel.recycle()
        }
    }

    fun hasState(tabId: String): Boolean {
        val source = fileFor(tabId) ?: return false
        val backup = File(directory, "${source.name}.backup")
        fun valid(file: File) = file.isFile && file.length() in 1..maxBytes.toLong()
        return valid(source) || valid(backup)
    }

    fun load(tabId: String): Bundle? {
        val source = fileFor(tabId) ?: return null
        val backup = File(directory, "${source.name}.backup")

        readBundle(source)?.let { return it }

        // Recover the previous valid file if the process died during replacement
        // or if a partially written primary cannot be unmarshalled.
        val recovered = readBundle(backup)
        if (recovered != null) {
            source.delete()
            backup.renameTo(source)
            return recovered
        }

        source.delete()
        backup.delete()
        return null
    }

    private fun readBundle(file: File): Bundle? {
        if (!file.isFile || file.length() !in 1..maxBytes.toLong()) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        val parcel = Parcel.obtain()
        return try {
            parcel.unmarshall(bytes, 0, bytes.size)
            parcel.setDataPosition(0)
            parcel.readBundle(TabNavigationStateStore::class.java.classLoader)
        } catch (_: Throwable) {
            null
        } finally {
            parcel.recycle()
        }
    }

    fun delete(tabId: String) {
        val source = fileFor(tabId) ?: return
        // Remove every artifact for this tab. Leaving a .backup file behind can
        // resurrect a tab after an explicit close or after a corrupt restore.
        source.delete()
        File(directory, "${source.name}.backup").delete()
        directory.listFiles()
            ?.filter { it.name.startsWith("${source.name}.") && it.name.endsWith(".tmp") }
            ?.forEach(File::delete)
    }

    fun deleteExcept(validTabIds: Set<String>) {
        directory.listFiles()?.forEach { file ->
            val tabId = when {
                file.name.endsWith(".bundle.backup") -> file.name.removeSuffix(".bundle.backup")
                file.name.endsWith(".bundle") -> file.name.removeSuffix(".bundle")
                else -> ""
            }
            val navigationFile = tabId.isNotEmpty()
            if (navigationFile && tabId !in validTabIds) file.delete()
            if (file.name.endsWith(".tmp")) file.delete()
        }
    }

    private fun fileFor(tabId: String): File? {
        if (!tabId.matches(TAB_ID_PATTERN)) return null
        return File(directory, "$tabId.bundle")
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 192 * 1024
        const val MAX_ALLOWED_BYTES = 512 * 1024
        private val TAB_ID_PATTERN = Regex("^[A-Za-z0-9_-]{1,96}$")
    }
}
