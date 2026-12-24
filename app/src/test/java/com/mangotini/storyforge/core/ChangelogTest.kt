package com.mangotini.storyforge.core

import com.mangotini.storyforge.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Checks the bundled changelog source: newest first back to 0.1.0, every release has short
 * plain-English changes, the first entry is this build's version, and the repository
 * CHANGELOG.md matches the generated text exactly so the app and the file stay in step.
 */
class ChangelogTest {

    private fun repoFile(name: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, name)
            if (candidate.exists()) return candidate
            dir = dir.parentFile
        }
        throw AssertionError("Could not find $name above ${File("").absolutePath}")
    }

    @Test
    fun releasesAreNewestFirstAndGoBackToTheFirstRelease() {
        val versions = Changelog.releases.map { it.version }
        assertTrue("Expected at least three releases", versions.size >= 3)
        val numeric = versions.map { version ->
            val parts = version.split(".")
            assertEquals("Version $version needs three numbers", 3, parts.size)
            parts.map { it.toInt() }
        }
        for (i in 0 until numeric.size - 1) {
            val newer = numeric[i]
            val older = numeric[i + 1]
            val newerIsHigher = newer[0] > older[0] ||
                (newer[0] == older[0] && newer[1] > older[1]) ||
                (newer[0] == older[0] && newer[1] == older[1] && newer[2] > older[2])
            assertTrue("Releases must be newest first: ${versions[i]} before ${versions[i + 1]}", newerIsHigher)
        }
        assertEquals("The first release was 0.1.0", "0.1.0", versions.last())
        assertEquals("No duplicate versions", versions.size, versions.toSet().size)
    }

    @Test
    fun firstReleaseMatchesTheAppVersion() {
        assertEquals("The newest changelog entry must be this build's version", BuildConfig.VERSION_NAME, Changelog.latest.version)
        assertTrue("The current version must be marked", Changelog.isCurrent(BuildConfig.VERSION_NAME))
        assertFalse("An older version must not be marked current", Changelog.isCurrent("0.2.0"))
    }

    @Test
    fun everyReleaseHasShortPlainEnglishChanges() {
        for (release in Changelog.releases) {
            assertTrue("${release.version} has no changes", release.changes.isNotEmpty())
            for (change in release.changes) {
                assertTrue("Empty change in ${release.version}", change.isNotBlank())
                assertTrue("Change is too long in ${release.version}: $change", change.length <= 300)
            }
        }
    }

    @Test
    fun repositoryChangelogMatchesTheBundledSource() {
        val file = repoFile("CHANGELOG.md")
        assertEquals(
            "CHANGELOG.md must match Changelog.markdown() from the bundled source",
            Changelog.markdown(),
            file.readText()
        )
    }
}
