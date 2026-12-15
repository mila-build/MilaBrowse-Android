package com.milagro.browser

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabNavigationStateStoreTest {
    @Test
    fun pruningKeepsBothPrimaryAndBackupFilesForLiveTabs() {
        val root = Files.createTempDirectory("mila-tab-state-test").toFile()
        val directory = File(root, "state").apply { mkdirs() }
        try {
            val active = File(directory, "active-tab.bundle").apply { writeText("active") }
            val activeBackup = File(directory, "active-tab.bundle.backup").apply { writeText("backup") }
            val closed = File(directory, "closed-tab.bundle").apply { writeText("closed") }
            val temporary = File(directory, "active-tab.bundle.interrupted.tmp").apply { writeText("partial") }

            TabNavigationStateStore(directory).deleteExcept(setOf("active-tab"))

            assertTrue("The live tab's primary state must remain.", active.isFile)
            assertTrue("The live tab's recovery backup must remain.", activeBackup.isFile)
            assertFalse("Closed-tab state must be pruned.", closed.exists())
            assertFalse("Interrupted temporary files must be pruned.", temporary.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun invalidTabIdsCannotDeleteFilesOutsideTheStateDirectory() {
        val root = Files.createTempDirectory("mila-tab-state-path-test").toFile()
        val directory = File(root, "state").apply { mkdirs() }
        val outside = File(root, "outside.bundle").apply { writeText("sentinel") }
        try {
            val store = TabNavigationStateStore(directory)

            store.delete("../outside")
            store.deleteExcept(setOf("../outside"))

            assertTrue("Invalid tab identifiers must not escape the state directory.", outside.isFile)
            assertTrue("Invalid tab identifiers must not create files.", directory.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }
}
