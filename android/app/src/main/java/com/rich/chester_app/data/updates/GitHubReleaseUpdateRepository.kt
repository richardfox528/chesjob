package com.rich.chester_app.data.updates

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal sealed interface GitHubUpdateCheck {
    data class UpToDate(val installedVersion: String) : GitHubUpdateCheck
    data class NoCompatibleApk(val latestVersion: String) : GitHubUpdateCheck
    data class Available(val apk: GitHubUpdateApk) : GitHubUpdateCheck
}

internal data class GitHubUpdateApk(
    val version: String,
    val abi: String,
    val name: String,
    val downloadUrl: String,
    val digest: String?,
    val size: Long,
)

internal data class ReleaseAssetMetadata(
    val name: String,
    val downloadUrl: String,
    val digest: String?,
    val size: Long,
)

internal class GitHubReleaseUpdateRepository(context: Context) {
    private val updateDirectory = File(context.applicationContext.cacheDir, "updates")
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()

    suspend fun checkForUpdate(
        installedVersion: String,
        supportedAbis: List<String>,
    ): GitHubUpdateCheck = withContext(Dispatchers.IO) {
        val installed = parseReleaseVersion(installedVersion)
            ?: throw IOException("Installed app version is not a supported release version.")
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
            .header("User-Agent", USER_AGENT)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GitHub release check failed with HTTP ${response.code}.")
            }
            val responseBody = response.body.string()
            if (responseBody.isBlank()) {
                throw IOException("GitHub returned an empty release response.")
            }
            val release = json.decodeFromString<GitHubReleaseResponse>(responseBody)
            val latest = parseReleaseVersion(release.tagName)
                ?: throw IOException("GitHub returned an invalid release version.")
            val versionLabel = latest.toString()
            if (latest <= installed) {
                return@withContext GitHubUpdateCheck.UpToDate(installed.toString())
            }

            val apk = findCompatibleUpdateApk(
                version = versionLabel,
                assets = release.assets.map {
                    ReleaseAssetMetadata(
                        name = it.name,
                        downloadUrl = it.downloadUrl,
                        digest = it.digest,
                        size = it.size,
                    )
                },
                supportedAbis = supportedAbis,
            ) ?: return@withContext GitHubUpdateCheck.NoCompatibleApk(versionLabel)

            GitHubUpdateCheck.Available(apk)
        }
    }

    suspend fun download(apk: GitHubUpdateApk): File = withContext(Dispatchers.IO) {
        validateAsset(apk)
        if (apk.size !in 1..MAX_APK_SIZE_BYTES) {
            throw IOException("GitHub release APK has an invalid file size.")
        }
        if (!updateDirectory.exists() && !updateDirectory.mkdirs()) {
            throw IOException("Could not create the app update cache.")
        }

        val temporaryFile = File(updateDirectory, "download.apk.part")
        val downloadedFile = File(updateDirectory, apk.name)
        temporaryFile.delete()

        val request = Request.Builder()
            .url(apk.downloadUrl)
            .header("User-Agent", USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("GitHub APK download failed with HTTP ${response.code}.")
                }
                validateFinalDownloadHost(response.request.url.host, response.request.url.scheme)
                val body = response.body
                val digest = MessageDigest.getInstance("SHA-256")
                var bytesWritten = 0L
                body.byteStream().use { input ->
                    FileOutputStream(temporaryFile).use { output ->
                        val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            bytesWritten += count
                            if (bytesWritten > apk.size) {
                                throw IOException("GitHub APK download exceeded its declared size.")
                            }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                    }
                }
                if (bytesWritten != apk.size) {
                    throw IOException("GitHub APK download size did not match release metadata.")
                }
                if (!matchesSha256Digest(apk.digest, digest.digest())) {
                    throw IOException("GitHub APK failed its SHA-256 integrity check.")
                }
                if (downloadedFile.exists() && !downloadedFile.delete()) {
                    throw IOException("Could not replace the cached GitHub APK.")
                }
                if (!temporaryFile.renameTo(downloadedFile)) {
                    throw IOException("Could not save the verified GitHub APK.")
                }
                downloadedFile
            }
        } catch (exception: Exception) {
            temporaryFile.delete()
            throw exception
        }
    }

    private fun validateAsset(apk: GitHubUpdateApk) {
        val expectedName = "chesjob-${apk.version}-${apk.abi}.apk"
        if (apk.name != expectedName || apk.abi !in RELEASE_SUPPORTED_ABIS) {
            throw IOException("GitHub release APK metadata is invalid.")
        }
        val url = apk.downloadUrl.toHttpUrlOrNull()
            ?: throw IOException("GitHub release APK URL is invalid.")
        if (
            url.scheme != "https" ||
            url.host != "github.com" ||
            !url.encodedPath.startsWith(RELEASE_DOWNLOAD_PATH)
        ) {
            throw IOException("GitHub release APK URL is not trusted.")
        }
    }

    private fun validateFinalDownloadHost(host: String, scheme: String) {
        if (
            scheme != "https" ||
            (host != "github.com" && !host.endsWith(".githubusercontent.com"))
        ) {
            throw IOException("GitHub redirected the APK download to an untrusted host.")
        }
    }

    @Serializable
    private data class GitHubReleaseResponse(
        @SerialName("tag_name") val tagName: String,
        val assets: List<GitHubReleaseAssetResponse> = emptyList(),
    )

    @Serializable
    private data class GitHubReleaseAssetResponse(
        val name: String,
        @SerialName("browser_download_url") val downloadUrl: String,
        val digest: String? = null,
        val size: Long,
    )

    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/richardfox528/chesjob/releases/latest"
        private const val GITHUB_API_VERSION = "2022-11-28"
        private const val USER_AGENT = "ChesJob-Android"
        private const val RELEASE_DOWNLOAD_PATH =
            "/richardfox528/chesjob/releases/download/"
        private const val MAX_APK_SIZE_BYTES = 200L * 1024L * 1024L
        private const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
        private val json = Json { ignoreUnknownKeys = true }
    }
}

internal data class NumericReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<NumericReleaseVersion> {
    override fun compareTo(other: NumericReleaseVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"
}

internal fun parseReleaseVersion(value: String): NumericReleaseVersion? {
    val normalized = value.removePrefix("chesjob-").removePrefix("v")
    val match = RELEASE_VERSION_PATTERN.matchEntire(normalized) ?: return null
    val major = match.groupValues[1].toIntOrNull() ?: return null
    val minor = match.groupValues[2].toIntOrNull() ?: return null
    val patch = match.groupValues[3].takeIf(String::isNotEmpty)?.toIntOrNull() ?: 0
    return NumericReleaseVersion(major, minor, patch)
}

private val RELEASE_VERSION_PATTERN = Regex("""(\d+)\.(\d+)(?:\.(\d+))?""")
private val SHA256_PATTERN = Regex("[0-9a-fA-F]{64}")
private val RELEASE_SUPPORTED_ABIS = setOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")

internal fun matchesSha256Digest(expectedDigest: String?, actualDigest: ByteArray): Boolean {
    val expected = expectedDigest?.removePrefix("sha256:")
        ?.takeIf(SHA256_PATTERN::matches)
        ?: return false
    val actual = actualDigest.joinToString(separator = "") { byte ->
        "%02x".format(byte.toInt() and 0xff)
    }
    return expected.equals(actual, ignoreCase = true)
}

internal fun findCompatibleUpdateApk(
    version: String,
    assets: List<ReleaseAssetMetadata>,
    supportedAbis: List<String>,
): GitHubUpdateApk? {
    val normalizedVersion = parseReleaseVersion(version)?.toString() ?: return null
    val assetsByName = assets.associateBy { it.name }
    return supportedAbis.firstNotNullOfOrNull { abi ->
        if (abi !in RELEASE_SUPPORTED_ABIS) {
            return@firstNotNullOfOrNull null
        }
        val name = "chesjob-$normalizedVersion-$abi.apk"
        assetsByName[name]?.let { asset ->
            GitHubUpdateApk(
                version = normalizedVersion,
                abi = abi,
                name = name,
                downloadUrl = asset.downloadUrl,
                digest = asset.digest,
                size = asset.size,
            )
        }
    }
}
