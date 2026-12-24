package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.StoryChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StructureTemplatesTest {

    @Test
    fun everyStructureChoiceHasAStoredTemplate() {
        for (choice in StoryChoices.structures) {
            val template = StructureTemplates.byKey(choice)
            assertNotNull("Missing beat sheet template for $choice", template)
            assertEquals(choice, template!!.key)
            assertTrue("Template ${template.key} needs a summary", template.summary.isNotBlank())
            assertTrue("Template ${template.key} needs a source note", template.source.isNotBlank())
        }
    }

    @Test
    fun publishedBeatSheetsHaveTheirExpectedBeatCounts() {
        assertEquals(8, StructureTemplates.byKey("Three-Act")!!.beats.size)
        assertEquals(8, StructureTemplates.byKey("Four-Act")!!.beats.size)
        assertEquals(7, StructureTemplates.byKey("Seven-Point")!!.beats.size)
        assertEquals(15, StructureTemplates.byKey("Save the Cat")!!.beats.size)
        assertEquals(12, StructureTemplates.byKey("Hero's Journey")!!.beats.size)
        assertEquals(8, StructureTemplates.byKey("Romance Beat Sheet")!!.beats.size)
        assertEquals(8, StructureTemplates.byKey("Mystery / Thriller")!!.beats.size)
        assertEquals(5, StructureTemplates.byKey("Slice of Life")!!.beats.size)
        assertTrue(StructureTemplates.byKey("Freeform")!!.beats.isEmpty())
    }

    @Test
    fun everyBeatHasATitleAndPlainEnglishPurpose() {
        for (template in StructureTemplates.all) {
            for (beat in template.beats) {
                assertTrue("${template.key} has a beat with no title", beat.title.isNotBlank())
                assertTrue("${template.key}: ${beat.title} has no purpose", beat.purpose.isNotBlank())
                assertTrue("${template.key}: ${beat.title} purpose is too short", beat.purpose.length >= 20)
            }
        }
    }

    @Test
    fun templateLookupIgnoresCaseAndWhitespace() {
        assertEquals("Save the Cat", StructureTemplates.byKey("  save the cat ")?.key)
        assertEquals(null, StructureTemplates.byKey("Not a real template"))
    }

    private fun beat(id: Long, position: Int, title: String, chapter: Int? = null, skipped: Boolean = false, purpose: String = "purpose $id") =
        Beat(id = id, storyId = 1, position = position, title = title, purpose = purpose, chapterNumber = chapter, isSkipped = skipped)

    @Test
    fun move_reordersBeatsAndRenumbersPositions() {
        val beats = listOf(beat(1, 0, "One"), beat(2, 1, "Two"), beat(3, 2, "Three"))
        val down = BeatSheetOps.move(beats, beatId = 1, delta = 1)
        assertEquals(listOf("Two", "One", "Three"), down.map { it.title })
        assertEquals(listOf(0, 1, 2), down.map { it.position })

        val up = BeatSheetOps.move(beats, beatId = 3, delta = -1)
        assertEquals(listOf("One", "Three", "Two"), up.map { it.title })
        assertEquals(listOf(0, 1, 2), up.map { it.position })

        // Moving past either end does nothing except keep positions tidy.
        assertEquals(listOf("One", "Two", "Three"), BeatSheetOps.move(beats, 1, -1).map { it.title })
        assertEquals(listOf("One", "Two", "Three"), BeatSheetOps.move(beats, 3, 1).map { it.title })
        assertEquals(listOf("One", "Two", "Three"), BeatSheetOps.move(beats, 99, 1).map { it.title })
    }

    @Test
    fun mappedBeats_keepsOrderAndActiveMappedSkipsSkippedBeats() {
        val beats = listOf(
            beat(1, 0, "First", chapter = 2),
            beat(2, 1, "Second", chapter = 1),
            beat(3, 2, "Third", chapter = 2, skipped = true),
            beat(4, 3, "Fourth", chapter = 2, purpose = "")
        )
        assertEquals(listOf("First", "Third", "Fourth"), BeatSheetOps.mappedToChapter(beats, 2).map { it.title })
        assertEquals("First", BeatSheetOps.activeMappedToChapter(beats, 2)?.title)
        assertEquals(null, BeatSheetOps.activeMappedToChapter(beats, 3))
    }

    private fun chapter(purpose: String = "", number: Int = 2) =
        Chapter(id = 5, storyId = 1, number = number, purpose = purpose)

    @Test
    fun purposeCheck_usesTheMappedBeatPurposeWhenChapterPurposeIsBlank() {
        val beats = listOf(
            beat(1, 0, "Midpoint", chapter = 2, purpose = "A reversal raises the stakes.")
        )
        val status = ChapterPurposeCheck.evaluate(chapter(purpose = "   "), beats)
        assertTrue(status.ready)
        assertTrue(status.fromBeat)
        assertEquals("A reversal raises the stakes.", status.effectivePurpose)
        assertEquals("Midpoint", status.beatTitle)
        assertEquals("", status.warning)
    }

    @Test
    fun purposeCheck_blocksWhenNoPurposeAndNoActiveBeatWithPurpose() {
        val noBeats = ChapterPurposeCheck.evaluate(chapter(purpose = ""), emptyList())
        assertFalse(noBeats.ready)
        assertTrue(noBeats.warning.contains("add a chapter purpose first"))

        val skipped = listOf(beat(1, 0, "Midpoint", chapter = 2, skipped = true, purpose = "A reversal raises the stakes."))
        val skippedStatus = ChapterPurposeCheck.evaluate(chapter(purpose = ""), skipped)
        assertFalse(skippedStatus.ready)
        assertTrue(skippedStatus.warning.contains("skipped"))

        val blankBeat = listOf(beat(1, 0, "Midpoint", chapter = 2, purpose = "  "))
        assertFalse(ChapterPurposeCheck.evaluate(chapter(purpose = ""), blankBeat).ready)

        // A beat mapped to another chapter does not unlock this one.
        val otherChapter = listOf(beat(1, 0, "Hook", chapter = 1, purpose = "Shows the start."))
        assertFalse(ChapterPurposeCheck.evaluate(chapter(purpose = "", number = 2), otherChapter).ready)
    }

    @Test
    fun purposeCheck_keepsTheChaptersOwnPurposeWhenPresent() {
        val beats = listOf(beat(1, 0, "Midpoint", chapter = 2, purpose = "A reversal raises the stakes."))
        val status = ChapterPurposeCheck.evaluate(chapter(purpose = "Mira opens the locked door."), beats)
        assertTrue(status.ready)
        assertFalse(status.fromBeat)
        assertEquals("Mira opens the locked door.", status.effectivePurpose)
        assertEquals("Midpoint", status.beatTitle)
    }
}
