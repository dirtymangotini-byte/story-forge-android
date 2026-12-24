package com.mangotini.storyforge.core

/** One released version and its plain-English list of changes. */
data class ChangelogRelease(
    val version: String,
    val changes: List<String>
)

/**
 * The single bundled source for what changed in each Story Forge version.
 *
 * The in-app "What's new" screen reads [releases] directly, and the repository CHANGELOG.md is
 * generated from the same list by [markdown]. A unit test fails when the two drift apart.
 */
object Changelog {

    /** Newest version first. The first entry must match the app's versionName. */
    val releases: List<ChangelogRelease> = listOf(
        ChangelogRelease(
            version = "0.3.0",
            changes = listOf(
                "Scene and sequel planner: plan a chapter or scene with scene goal, conflict, and setback, then sequel reaction, dilemma, and decision.",
                "Try-fail cycles: track attempts toward a goal and their outcomes. The app counts the fails before the win and flags a goal that is won too easily.",
                "Promise and payoff register: register a promise set up in a chapter and tie it to the chapter that pays it off. The continuity check warns about promises still unpaid.",
                "Chapter AI prompts now include scene and sequel plans, try-fail cycles, and promise and payoff notes.",
                "A What's new screen in Settings and a CHANGELOG.md file, both built from the same bundled text. Works offline.",
                "Database update 2 to 3 adds tables for the new planning tools. Existing stories keep every row."
            )
        ),
        ChangelogRelease(
            version = "0.2.0",
            changes = listOf(
                "In-app updates: check GitHub Releases, see the installed version and build, read what changed, download the APK, check its package, version, and signing key, then open the Android installer. One quiet check a day.",
                "Beat sheets: pick a structure template, rename, reorder, or skip beats, map beats to chapters, and use each beat's plain-English purpose in the chapter-purpose check.",
                "Continuity check: lists open bible notes and summary threads, flags chapter purposes not tied to an arc goal or beat, and flags promise sentences with no payoff yet. Uses your own text only."
            )
        ),
        ChangelogRelease(
            version = "0.1.0",
            changes = listOf(
                "Offline-first story workspace with Overview, Bible, Arcs, and Chapters tabs.",
                "Bring-your-own-key AI providers: OpenAI-compatible, Anthropic, and Gemini, with keys encrypted by Android Keystore.",
                "Chapter editor with Generate, Stop, Continue, Regenerate, Rewrite selection, manual edit, and full version history.",
                "New story wizard and Markdown export preview."
            )
        )
    )

    /** The newest release, which is the version in this build. */
    val latest: ChangelogRelease get() = releases.first()

    /** True when [version] is the newest version in this list. */
    fun isCurrent(version: String): Boolean = version == latest.version

    /** Renders the repository CHANGELOG.md text from [releases]. */
    fun markdown(): String {
        val builder = StringBuilder()
        builder.append("# Changelog\n\n")
        builder.append("Story Forge changes, newest first.\n")
        for (release in releases) {
            builder.append("\n## ").append(release.version).append("\n\n")
            for (change in release.changes) {
                builder.append("- ").append(change).append("\n")
            }
        }
        return builder.toString()
    }
}
