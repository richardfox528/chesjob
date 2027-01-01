package com.rich.chester_app.data.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class GitHubReleaseUpdateRepositoryTest {
    @Test
    fun parsesReleaseTagsAndComparesVersionsNumerically() {
        val tagged = parseReleaseVersion("chesjob-v1.12.3")
        val short = parseReleaseVersion("1.12")

        assertEquals(NumericReleaseVersion(1, 12, 3), tagged)
        assertEquals(NumericReleaseVersion(1, 12, 0), short)
        assertTrue(tagged!! > parseReleaseVersion("chesjob-v1.9.9")!!)
        assertNull(parseReleaseVersion("chesjob-v1.2.3-beta"))
        assertNull(parseReleaseVersion("release-1.2.3"))
    }

    @Test
    fun selectsTheFirstAvailableSupportedDeviceAbi() {
        val selected = findCompatibleUpdateApk(
            version = "chesjob-v2.0.1",
            assets = listOf(
                releaseAsset("chesjob-2.0.1-x86_64.apk"),
                releaseAsset("chesjob-2.0.1-arm64-v8a.apk"),
            ),
            supportedAbis = listOf("arm64-v8a", "x86_64"),
        )

        assertEquals("arm64-v8a", selected?.abi)
        assertEquals("2.0.1", selected?.version)
    }

    @Test
    fun doesNotSelectUnsupportedOrUnavailableAbis() {
        val assets = listOf(releaseAsset("chesjob-2.0.1-mips.apk"))

        assertNull(findCompatibleUpdateApk("2.0.1", assets, listOf("mips")))
        assertNull(findCompatibleUpdateApk("2.0.1", assets, listOf("arm64-v8a")))
    }

    @Test
    fun validatesSha256DigestAndRejectsMissingOrIncorrectValues() {
        val actual = MessageDigest.getInstance("SHA-256").digest("abc".toByteArray())

        assertTrue(
            matchesSha256Digest(
                "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                actual,
            ),
        )
        assertFalse(matchesSha256Digest(null, actual))
        assertFalse(matchesSha256Digest("sha256:invalid", actual))
        assertFalse(
            matchesSha256Digest(
                "sha256:0000000000000000000000000000000000000000000000000000000000000000",
                actual,
            ),
        )
    }

    private fun releaseAsset(name: String) = ReleaseAssetMetadata(
        name = name,
        downloadUrl = "https://github.com/richardfox528/chesjob/releases/download/test/$name",
        digest = null,
        size = 1L,
    )
}
