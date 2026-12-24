package com.mangotini.storyforge.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {

    private val releaseJson = """
        {
          "tag_name": "v0.2.0",
          "name": "Story Forge v0.2.0",
          "html_url": "https://github.com/dirtymangotini-byte/story-forge-android/releases/tag/v0.2.0",
          "body": "Version 0.2.0 · build 2\n\nDebug build of Story Forge for Android.\n\nInstall from the APK.",
          "assets": [
            {"name": "other.txt", "browser_download_url": "https://example.com/other.txt"},
            {"name": "story-forge-0.2.0-debug.apk", "browser_download_url": "https://example.com/story-forge-0.2.0-debug.apk"}
          ]
        }
    """.trimIndent()

    private fun info(version: String, build: Int) = UpdateInfo(
        versionName = version,
        buildNumber = build,
        notes = "notes",
        apkUrl = "https://example.com/story-forge.apk",
        releaseUrl = "https://example.com/release"
    )

    @Test
    fun parseReleaseJson_readsTheVersionMarkerNotesAndVersionedAssetUrl() {
        val parsed = UpdateCheck.parseReleaseJson(releaseJson)
        assertNotNull(parsed)
        parsed!!
        assertEquals("0.2.0", parsed.versionName)
        assertEquals(2, parsed.buildNumber)
        assertEquals("https://example.com/story-forge-0.2.0-debug.apk", parsed.apkUrl)
        assertEquals("Debug build of Story Forge for Android.\n\nInstall from the APK.", parsed.notes)
        assertTrue(parsed.releaseUrl.contains("v0.2.0"))
        assertEquals("0.2.0-2", parsed.key)
    }

    @Test
    fun assetNameFor_putsTheVersionInTheFileName() {
        assertEquals("story-forge-0.2.0-debug.apk", UpdateCheck.assetNameFor("0.2.0"))
        assertEquals("story-forge-0.3.1-debug.apk", UpdateCheck.assetNameFor("v0.3.1"))
        assertEquals("v0.2.0", UpdateCheck.releaseTagFor("0.2.0"))
        assertEquals("v0.3.1", UpdateCheck.releaseTagFor("v0.3.1"))
    }

    @Test
    fun parseReleaseJson_fallsBackToAnotherVersionedNameOrTheLegacyName() {
        // A release with a different version in the file name still resolves.
        val otherVersion = releaseJson.replace(
            "\"name\": \"story-forge-0.2.0-debug.apk\"",
            "\"name\": \"story-forge-0.3.0-debug.apk\""
        )
        assertEquals(
            "https://example.com/story-forge-0.2.0-debug.apk",
            UpdateCheck.parseReleaseJson(otherVersion)?.apkUrl
        )

        // An older release with the fixed legacy name still resolves.
        val legacy = releaseJson.replace(
            "\"name\": \"story-forge-0.2.0-debug.apk\"",
            "\"name\": \"story-forge-android-debug.apk\""
        )
        assertEquals(
            "https://example.com/story-forge-0.2.0-debug.apk",
            UpdateCheck.parseReleaseJson(legacy)?.apkUrl
        )
    }

    @Test
    fun parseReleaseJson_prefersTheExactVersionAssetWhenSeveralExist() {
        val both = releaseJson.replace(
            """{"name": "other.txt", "browser_download_url": "https://example.com/other.txt"},""",
            """{"name": "story-forge-android-debug.apk", "browser_download_url": "https://example.com/old.apk"},
               {"name": "other.txt", "browser_download_url": "https://example.com/other.txt"},"""
        )
        assertEquals(
            "https://example.com/story-forge-0.2.0-debug.apk",
            UpdateCheck.parseReleaseJson(both)?.apkUrl
        )
    }

    @Test
    fun parseReleaseJson_rejectsMissingAssetOrMarkerOrBadJson() {
        val noAsset = releaseJson.replace("story-forge-0.2.0-debug.apk", "something-else.apk")
        assertNull(UpdateCheck.parseReleaseJson(noAsset))
        val noMarker = releaseJson.replace("Version 0.2.0 · build 2", "No version here")
        assertNull(UpdateCheck.parseReleaseJson(noMarker))
        assertNull(UpdateCheck.parseReleaseJson("not json"))
    }

    @Test
    fun cleanNotes_removesTheMarkerLineAndFallsBackWhenEmpty() {
        assertEquals("Just a note.", UpdateCheck.cleanNotes("Version 0.2.0 · build 2\n\nJust a note."))
        assertEquals("A new version of Story Forge is ready.", UpdateCheck.cleanNotes("Version 0.2.0 · build 2\n"))
    }

    @Test
    fun isNewer_comparesVersionNameThenBuildNumber() {
        assertTrue(UpdateCheck.isNewer(info("0.3.0", 1), localVersion = "0.2.0", localBuild = 2))
        assertFalse(UpdateCheck.isNewer(info("0.2", 1), localVersion = "0.2.0", localBuild = 2))
        // Same version name: the build number (versionCode) decides.
        assertTrue(UpdateCheck.isNewer(info("0.2.0", 3), localVersion = "0.2.0", localBuild = 2))
        assertFalse(UpdateCheck.isNewer(info("0.2.0", 2), localVersion = "0.2.0", localBuild = 2))
        assertFalse(UpdateCheck.isNewer(info("0.2.0", 1), localVersion = "0.2.0", localBuild = 2))
        assertFalse(UpdateCheck.isNewer(info("0.1.0", 99), localVersion = "0.2.0", localBuild = 2))
        assertTrue(UpdateCheck.isNewer(info("1.0.0", 0), localVersion = "0.9.9", localBuild = 999))
    }

    @Test
    fun sameVersionOlderBuild_offersUpdate() {
        // Installed build 2, release build 3 of the same version: this is an update.
        assertTrue(UpdateCheck.isNewer(info("0.2.0", 3), localVersion = "0.2.0", localBuild = 2))
    }

    @Test
    fun sameVersionSameBuild_saysUpToDate() {
        assertFalse(UpdateCheck.isNewer(info("0.2.0", 2), localVersion = "0.2.0", localBuild = 2))
    }

    @Test
    fun sameVersionNewerLocalBuild_saysUpToDate() {
        assertFalse(UpdateCheck.isNewer(info("0.2.0", 2), localVersion = "0.2.0", localBuild = 3))
    }

    @Test
    fun newerVersion_offersUpdate() {
        assertTrue(UpdateCheck.isNewer(info("0.3.0", 3), localVersion = "0.2.0", localBuild = 2))
    }

    @Test
    fun updateKey_changesWithTheBuildNumber() {
        assertTrue(info("0.2.0", 2).key != info("0.2.0", 3).key)
    }

    private fun release(tag: String, version: String, build: Int, asset: String) = """
        {
          "tag_name": "$tag",
          "html_url": "https://github.com/dirtymangotini-byte/story-forge-android/releases/tag/$tag",
          "body": "Version $version · build $build\n\nNotes for $version.",
          "assets": [
            {"name": "$asset", "browser_download_url": "https://example.com/$asset"}
          ]
        }
    """.trimIndent()

    @Test
    fun parseReleasesJson_picksTheNewestVersionedRelease() {
        val list = "[" + listOf(
            release("android-latest", "0.2.0", 2, "story-forge-0.2.0-debug.apk"),
            release("v0.1.0", "0.1.0", 1, "story-forge-0.1.0-debug.apk"),
            release("v0.2.0", "0.2.0", 2, "story-forge-0.2.0-debug.apk")
        ).joinToString(",") + "]"
        val parsed = UpdateCheck.parseReleasesJson(list)
        assertNotNull(parsed)
        assertEquals("0.2.0", parsed!!.versionName)
        assertEquals(2, parsed.buildNumber)
        assertEquals("https://example.com/story-forge-0.2.0-debug.apk", parsed.apkUrl)
        assertEquals(
            "https://github.com/dirtymangotini-byte/story-forge-android/releases/tag/v0.2.0",
            parsed.releaseUrl
        )
    }

    @Test
    fun parseReleasesJson_ignoresAndroidLatestWhenAVersionedReleaseExists() {
        val list = "[" + listOf(
            release("v0.2.0", "0.2.0", 2, "story-forge-0.2.0-debug.apk"),
            release("android-latest", "0.9.9", 99, "story-forge-0.9.9-debug.apk")
        ).joinToString(",") + "]"
        val parsed = UpdateCheck.parseReleasesJson(list)
        assertEquals("0.2.0", parsed?.versionName)
        assertEquals(2, parsed?.buildNumber)
        assertEquals(
            "https://github.com/dirtymangotini-byte/story-forge-android/releases/tag/v0.2.0",
            parsed?.releaseUrl
        )
    }

    @Test
    fun parseReleasesJson_sameVersionKeepsTheHigherBuild() {
        val list = "[" + listOf(
            release("v0.2.0", "0.2.0", 2, "story-forge-0.2.0-debug.apk"),
            release("v0.2.0", "0.2.0", 3, "story-forge-0.2.0-debug.apk"),
            release("android-latest", "0.2.0", 4, "story-forge-0.2.0-debug.apk")
        ).joinToString(",") + "]"
        val parsed = UpdateCheck.parseReleasesJson(list)
        assertEquals(3, parsed?.buildNumber)
        assertEquals(
            "https://github.com/dirtymangotini-byte/story-forge-android/releases/tag/v0.2.0",
            parsed?.releaseUrl
        )
    }

    @Test
    fun parseReleasesJson_fallsBackToAndroidLatestOnlyWhenNoVersionedReleaseExists() {
        val list = "[" + release("android-latest", "0.2.0", 2, "story-forge-0.2.0-debug.apk") + "]"
        assertEquals(2, UpdateCheck.parseReleasesJson(list)?.buildNumber)
        assertNull(UpdateCheck.parseReleasesJson("[]"))
        assertNull(UpdateCheck.parseReleasesJson("not json"))
    }

    @Test
    fun compareVersions_handlesDifferentLengthsAndLeadingV() {
        assertTrue(UpdateCheck.compareVersions("0.10.0", "0.9.0") > 0)
        assertTrue(UpdateCheck.compareVersions("v0.2", "0.2.0") == 0)
        assertTrue(UpdateCheck.compareVersions("0.2.0", "0.2.1") < 0)
        assertEquals(listOf(1, 2, 3), UpdateCheck.parseVersion("1.2.3"))
    }

    @Test
    fun shouldAutoCheck_runsOncePerEpochDay() {
        assertTrue(UpdateCheck.shouldAutoCheck(null, 20_000))
        assertTrue(UpdateCheck.shouldAutoCheck(19_999, 20_000))
        assertFalse(UpdateCheck.shouldAutoCheck(20_000, 20_000))
    }

    @Test
    fun releasesUrl_pointsAtTheStoryForgeRepository() {
        assertEquals(
            "https://api.github.com/repos/dirtymangotini-byte/story-forge-android/releases?per_page=30",
            UpdateCheck.releasesUrl()
        )
        assertEquals(
            "http://127.0.0.1:1234/repos/dirtymangotini-byte/story-forge-android/releases?per_page=30",
            UpdateCheck.releasesUrl("http://127.0.0.1:1234/")
        )
    }
}
