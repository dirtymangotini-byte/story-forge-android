package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter

/** Result of the chapter-purpose check: is this chapter ready to generate? */
data class ChapterPurposeStatus(
    val ready: Boolean,
    val fromBeat: Boolean,
    val effectivePurpose: String,
    val beatTitle: String?,
    val warning: String
)

/**
 * The chapter-purpose check. A chapter is ready when it has its own purpose, or when an
 * active (not skipped) beat from the story's beat sheet is mapped to it and that beat has a
 * plain-English purpose. A skipped beat never unlocks generation.
 */
object ChapterPurposeCheck {

    fun evaluate(chapter: Chapter, beats: List<Beat>): ChapterPurposeStatus {
        val own = chapter.purpose.trim()
        val mappedActive = beats.filter { !it.isSkipped && it.chapterNumber == chapter.number }
            .sortedWith(compareBy({ it.position }, { it.id }))
        val beatWithPurpose = mappedActive.firstOrNull { it.purpose.isNotBlank() }
        if (own.isNotBlank()) {
            return ChapterPurposeStatus(
                ready = true,
                fromBeat = false,
                effectivePurpose = own,
                beatTitle = mappedActive.firstOrNull()?.title?.trim()?.takeIf { it.isNotBlank() },
                warning = ""
            )
        }
        if (beatWithPurpose != null) {
            return ChapterPurposeStatus(
                ready = true,
                fromBeat = true,
                effectivePurpose = beatWithPurpose.purpose.trim(),
                beatTitle = beatWithPurpose.title.trim().ifBlank { "Untitled beat" },
                warning = ""
            )
        }
        val skippedMapped = beats.any { it.isSkipped && it.chapterNumber == chapter.number }
        val warning = if (skippedMapped) {
            "Generation is blocked: add a chapter purpose first. The beat mapped to this chapter is skipped."
        } else {
            "Generation is blocked: add a chapter purpose first."
        }
        return ChapterPurposeStatus(
            ready = false,
            fromBeat = false,
            effectivePurpose = "",
            beatTitle = null,
            warning = warning
        )
    }
}
