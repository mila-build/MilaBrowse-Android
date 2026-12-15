package com.milagro.browser

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabNavigationStateStoreTest {
    @Test
    fun deletingATabRemovesPrimaryBackupAndTemporaryNavigationFiles() {
        val directory = Files.createTempDirectory("mila-tab-state").toFile()
        try {
            val store = TabNavigationStateStore(directory)
            val primary = File(directory, "tab-123.bundle")
            val backup = File(directory, "tab-123.bundle.backup")
            val temporary = File(directory, "tab-123.bundle.pending.tmp")
            val otherTab = File(directory, "tab-456.bundle.backup")

            primary.writeBytes(byteArrayOf(1, 2, 3))
            backup.writeBytes(byteArrayOf(4, 5, 6))
            temporary.writeBytes(byteArrayOf(7, 8, 9))
            otherTab.writeBytes(byteArrayOf(10, 11, 12))

            assertTrue(store.hasState("tab-123"))
            store.delete("tab-123")

            assertFalse(primary.exists())
            assertFalse(backup.exists())
            assertFalse(temporary.exists())
            assertTrue(otherTab.exists())
            assertFalse(store.hasState("tab-123"))
            assertTrue(store.hasState("tab-456"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun invalidAndOversizedFilesDoNotCountAsRecoverableState() {
        val directory = Files.createTempDirectory("mila-tab-state-size").toFile()
        try {
            val store = TabNavigationStateStore(directory, maxBytes = 1024)
            val primary = File(directory, "tab-123.bundle")
            primary.createNewFile()
            assertFalse(store.hasState("tab-123"))

            primary.writeBytes(ByteArray(1025))
            assertFalse(store.hasState("tab-123"))

            File(directory, "tab-123.bundle.backup").writeBytes(ByteArray(1024))
            assertTrue(store.hasState("tab-123"))
        } finally {
            directory.deleteRecursively()
        }
    }
}
