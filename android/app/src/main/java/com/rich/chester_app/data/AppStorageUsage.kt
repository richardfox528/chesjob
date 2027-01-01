package com.rich.chester_app.data

import android.content.Context
import com.rich.chester_app.backend.BackendFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Disk usage of files stored inside the app, split into cache and app data. */
data class AppStorageBreakdown(
    val cacheBytes: Long,
    val dataBytes: Long,
)

/** Measures the disk space occupied by data stored inside the app. */
object AppStorageUsage {
    suspend fun measure(context: Context): AppStorageBreakdown = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val dataDir = File(appContext.applicationInfo.dataDir)
        val cacheDirs = listOfNotNull(appContext.cacheDir, appContext.codeCacheDir)
        val localCacheDb = appContext.getDatabasePath(BackendFiles.LOCAL_CACHE)
        breakdown(
            dataDir = dataDir,
            cacheDirs = cacheDirs,
            cacheFiles = sqliteFiles(localCacheDb),
        )
    }

    suspend fun clearAppCache(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        clearDirectories(listOfNotNull(appContext.cacheDir, appContext.codeCacheDir))
    }

    internal fun breakdown(
        dataDir: File?,
        cacheDirs: List<File>,
        cacheFiles: List<File> = emptyList(),
    ): AppStorageBreakdown {
        if (dataDir == null || !dataDir.exists()) return AppStorageBreakdown(0L, 0L)
        val cacheRoots = cacheDirs
            .map { it.absoluteFile }
            .distinctBy { it.path }
        val cacheFilePaths = cacheFiles
            .map { it.absoluteFile.path }
            .toSet()
        var cacheBytes = 0L
        var dataBytes = 0L
        try {
            dataDir.walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    val path = file.absoluteFile.path
                    val inCacheDirectory = cacheRoots.any { root ->
                        path == root.path || path.startsWith(root.path + File.separator)
                    }
                    if (inCacheDirectory || path in cacheFilePaths) {
                        cacheBytes += file.length()
                    } else {
                        dataBytes += file.length()
                    }
                }
        } catch (_: Exception) {
            // Return the bytes measured so far if part of the tree is unreadable.
        }
        return AppStorageBreakdown(cacheBytes = cacheBytes, dataBytes = dataBytes)
    }

    internal fun clearDirectories(directories: List<File>) {
        directories
            .map { it.absoluteFile }
            .distinctBy { it.path }
            .forEach { directory ->
                if (!directory.exists()) return@forEach
                directory.listFiles()?.forEach { child ->
                    try {
                        child.deleteRecursively()
                    } catch (_: Exception) {
                        // Ignore individual files that cannot be removed.
                    }
                }
            }
    }

    internal fun directoryBytes(directory: File?): Long {
        if (directory == null || !directory.exists()) return 0L
        return runCatching {
            directory.walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun sqliteFiles(database: File): List<File> = listOf(
        database,
        File(database.path + "-wal"),
        File(database.path + "-shm"),
        File(database.path + "-journal"),
    )
}
