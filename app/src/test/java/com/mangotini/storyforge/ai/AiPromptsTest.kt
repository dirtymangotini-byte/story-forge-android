package com.mangotini.storyforge.ai

import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.SubArc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPromptsTest {

    @Test
    fun parseArcGoalsReadsLabelledLinesAndUnknowns() {
        val raw = """
            1. **STORY QUESTION:** Will Mira reclaim the forge?
            PROTAGONIST_WANT: To reopen her family's forge.
            PROTAGONIST_NEED: To accept help.
            THEME: UNKNOWN
            PROMISED ENDING FEELING: Warm and earned
            MUST_BE_TRUE_AT_END: The village trusts Mira.
        """.trimIndent()
        val proposal = AiPrompts.parseArcGoals(raw)
        assertEquals("Will Mira reclaim the forge?", proposal.question)
        assertEquals("To reopen her family's forge.", proposal.want)
        assertEquals("To accept help.", proposal.need)
        assertEquals("", proposal.theme)
        assertEquals("Warm and earned", proposal.promisedFeeling)
        assertEquals("The village trusts Mira.", proposal.mustBeTrue)
        assertEquals(1, proposal.missingCount)
    }

    @Test
    fun parseArcGoalsRejectsNonLabelledReply() {
        val error = assertThrows(AiParseException::class.java) {
            AiPrompts.parseArcGoals("Sorry, I cannot help with that.")
        }
        assertTrue(error.rawReply.contains("Sorry"))
    }

    @Test
    fun parseTargetReadsJsonInsideFenceAndMatchesSubArcs() {
        val arcs = listOf(
            SubArc(id = 4, storyId = 1, title = "The Bell Mystery", kind = "Mystery"),
            SubArc(id = 7, storyId = 1, title = "Mira and Tom", kind = "Relationship")
        )
        val raw = """
            Here is the target:
            ```json
            {
              "title": "The Bell Tolls",
              "pov": "Mira",
              "place": "The Old Bell Tower",
              "cast": ["Mira", "Tom"],
              "purpose": "Mira discovers the bell was rung deliberately.",
              "beats": ["Climb the tower\nFind fresh rope\nHear footsteps below"],
              "subArcs": ["The Bell Mystery", "Made-up thread"]
            }
            ```
        """.trimIndent()
        val proposal = AiPrompts.parseTarget(raw, arcs)
        assertEquals("The Bell Tolls", proposal.title)
        assertEquals("Mira, Tom", proposal.cast)
        assertEquals(listOf(4L), proposal.subArcIds)
        assertEquals(listOf("Made-up thread"), proposal.ignoredSubArcNames)
        assertTrue(proposal.beats.contains("Find fresh rope"))
    }

    @Test
    fun parseTargetReportsNotEnoughDetail() {
        val error = assertThrows(AiParseException::class.java) {
            AiPrompts.parseTarget("""{"error":"NOT ENOUGH STORY DETAIL"}""", emptyList())
        }
        assertTrue(error.message!!.contains("not enough story detail"))
    }

    @Test
    fun targetPromptIncludesBibleAndLimitsEarlierChapters() {
        val story = Story(id = 1, title = "The Bell", premise = "A bell rings under the sea.")
        val chapters = (1..12).map { Chapter(id = it.toLong(), storyId = 1, number = it, purpose = "Purpose $it") }
        val prompt = AiPrompts.targetWithBible(
            story = story,
            subArcs = listOf(SubArc(id = 1, storyId = 1, title = "Main thread")),
            existingChapters = chapters,
            chapter = Chapter(id = 99, storyId = 1, number = 13, targetWords = 2000),
            characterLines = listOf("Mira (Smith): steady hands, stubborn"),
            placeLines = listOf("The tower: cold stone")
        )
        assertTrue(prompt.user.contains("Mira (Smith): steady hands, stubborn"))
        assertTrue(prompt.user.contains("Showing the latest 10"))
        assertTrue(prompt.user.contains("Chapter 3") && !prompt.user.contains("Chapter 1 — purpose"))
        assertTrue(prompt.user.contains("Target chapter: Chapter 13"))
        assertTrue(prompt.system.contains("NOT ENOUGH STORY DETAIL"))
    }

    @Test
    fun parseSummaryStripsCodeFence() {
        val raw = "```\nMira found the bell. Tom lied about the rope.\n```"
        assertEquals("Mira found the bell. Tom lied about the rope.", AiPrompts.parseSummary(raw))
        assertThrows(AiParseException::class.java) { AiPrompts.parseSummary("   ") }
    }
}
