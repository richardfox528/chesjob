package com.rich.chester_app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AppStorageUsageTest {
    @Test
    fun sumsFileSizesInDirectoryTree() {
        val root = Files.createTempDirectory("storage-usage").toFile()
        try {
            val nested = File(root, "nested").apply { mkdirs() }
            File(root, "a.bin").writeBytes(ByteArray(4))
            File(nested, "b.bin").writeBytes(ByteArray(6))

            assertEquals(10L, AppStorageUsage.directoryBytes(root))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun missingDirectoryCountsAsZeroBytes() {
        val missing = File("definitely-missing-storage-usage-dir")
        assertEquals(0L, AppStorageUsage.directoryBytes(missing))
        assertEquals(0L, AppStorageUsage.directoryBytes(null))
    }

    @Test
    fun splitsCacheAndAppDataBytes() {
        val dataRoot = Files.createTempDirectory("storage-breakdown").toFile()
        try {
            val cacheDir = File(dataRoot, "cache").apply { mkdirs() }
            val codeCacheDir = File(dataRoot, "code_cache").apply { mkdirs() }
            val filesDir = File(dataRoot, "files").apply { mkdirs() }
            val databasesDir = File(dataRoot, "databases").apply { mkdirs() }
            File(cacheDir, "render.tmp").writeBytes(ByteArray(3))
            File(codeCacheDir, "compiled.bin").writeBytes(ByteArray(2))
            File(filesDir, "cv.pdf").writeBytes(ByteArray(10))
            val cacheDb = File(databasesDir, "job_assistant_local.db")
            cacheDb.writeBytes(ByteArray(4))
            File(databasesDir, "job_assistant_local.db-wal").writeBytes(ByteArray(1))
            File(databasesDir, "job_assistant_local.db-shm").writeBytes(ByteArray(1))

            val breakdown = AppStorageUsage.breakdown(
                dataDir = dataRoot,
                cacheDirs = listOf(cacheDir, codeCacheDir),
                cacheFiles = listOf(
                    cacheDb,
                    File(cacheDb.path + "-wal"),
                    File(cacheDb.path + "-shm"),
                ),
            )

            assertEquals(11L, breakdown.cacheBytes)
            assertEquals(10L, breakdown.dataBytes)
        } finally {
            dataRoot.deleteRecursively()
        }
    }

    @Test
    fun clearDirectoriesDeletesOnlyDirectoryContents() {
        val root = Files.createTempDirectory("storage-clear").toFile()
        try {
            val cacheDir = File(root, "cache").apply { mkdirs() }
            val nested = File(cacheDir, "nested").apply { mkdirs() }
            File(nested, "temp.bin").writeBytes(ByteArray(5))
            val keepDir = File(root, "files").apply { mkdirs() }
            val keepFile = File(keepDir, "cv.pdf").apply { writeBytes(ByteArray(7)) }

            AppStorageUsage.clearDirectories(listOf(cacheDir))

            assertTrue(cacheDir.isDirectory)
            assertFalse(File(nested, "temp.bin").exists())
            assertFalse(nested.exists())
            assertTrue(keepFile.isFile)
            assertEquals(7L, keepFile.length())
        } finally {
            root.deleteRecursively()
        }
    }
}
