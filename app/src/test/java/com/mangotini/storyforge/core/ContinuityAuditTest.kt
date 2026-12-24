package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.ContinuityEntry
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryDetail
import com.mangotini.storyforge.data.StoryPromise
import com.mangotini.storyforge.data.SubArc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuityAuditTest {

    private fun story(
        summary: String = "",
        arcQuestion: String = "",
        arcWant: String = "",
        arcNeed: String = "",
        arcTheme: String = "",
        arcPromisedFeeling: String = "",
        arcMustBeTrue: String = ""
    ) = Story(
        id = 1,
        title = "The Bell Below",
        summary = summary,
        arcQuestion = arcQuestion,
        arcWant = arcWant,
        arcNeed = arcNeed,
        arcTheme = arcTheme,
        arcPromisedFeeling = arcPromisedFeeling,
        arcMustBeTrue = arcMustBeTrue
    )

    private fun chapter(number: Int, purpose: String = "", title: String = "") =
        Chapter(id = number.toLong(), storyId = 1, number = number, title = title, purpose = purpose)

    private fun detail(
        story: Story = story(),
        chapters: List<Chapter> = listOf(chapter(1), chapter(2)),
        continuity: List<ContinuityEntry> = emptyList(),
        subArcs: List<SubArc> = emptyList(),
        beats: List<Beat> = emptyList(),
        promises: List<StoryPromise> = emptyList()
    ) = StoryDetail(
        story = story,
        chapters = chapters,
        continuity = continuity,
        subArcs = subArcs,
        beats = beats,
        promises = promises
    )

    private fun beat(id: Long, position: Int, title: String, chapterNumber: Int?, purpose: String = "purpose $id", skipped: Boolean = false) =
        Beat(id = id, storyId = 1, position = position, title = title, purpose = purpose, chapterNumber = chapterNumber, isSkipped = skipped)

    @Test
    fun bibleNotes_areListedExactlyAsWritten() {
        val entry = ContinuityEntry(id = 1, storyId = 1, kind = "Object", text = "Mira carries her father's key.")
        val report = ContinuityAudit.run(detail(continuity = listOf(entry)), emptyMap())
        assertEquals(1, report.bibleNotes.size)
        assertEquals("Object", report.bibleNotes[0].kind)
        assertEquals("Mira carries her father's key.", report.bibleNotes[0].text)
    }

    @Test
    fun summaryThreads_quoteOnlySentencesWithOpenCues() {
        val text = "Mira heard the bell. The water rose overnight. Mira still does not know who rang it. Will the tower open?"
        val report = ContinuityAudit.run(detail(story = story(summary = text)), emptyMap())
        assertTrue(report.summaryPresent)
        assertEquals(
            listOf("Mira still does not know who rang it.", "Will the tower open?"),
            report.summaryThreads
        )
    }

    @Test
    fun summaryThreads_nothingFoundWhenSummaryIsBlankOrCalm() {
        val blank = ContinuityAudit.run(detail(story = story(summary = "   ")), emptyMap())
        assertFalse(blank.summaryPresent)
        assertTrue(blank.summaryThreads.isEmpty())

        val calm = ContinuityAudit.run(detail(story = story(summary = "Mira heard the bell. The water rose overnight.")), emptyMap())
        assertTrue(calm.summaryPresent)
        assertTrue(calm.summaryThreads.isEmpty())
    }

    @Test
    fun untiedChapters_flagsBlankPurposeAndUnconnectedPurpose() {
        val report = ContinuityAudit.run(
            detail(chapters = listOf(chapter(1, "Mira climbs the tower and finds fresh rope."), chapter(2, ""))),
            emptyMap()
        )
        assertEquals(2, report.chaptersChecked)
        assertEquals(2, report.untiedChapters.size)
        val first = report.untiedChapters.first { it.chapterNumber == 1 }
        assertTrue(first.message.contains("not tied to any arc goal or beat"))
        assertTrue(first.message.contains("No arc goals or sub-arcs are set yet"))
        val second = report.untiedChapters.first { it.chapterNumber == 2 }
        assertTrue(second.message.contains("no purpose yet"))
    }

    @Test
    fun untiedChapters_tiedBySharedWordsWithArcGoalsOrSubArcs() {
        val tied = detail(
            story = story(arcWant = "To save the village", arcQuestion = "Will the reservoir hold?"),
            chapters = listOf(chapter(1, "Mira protects the village from the flood."))
        )
        assertTrue(ContinuityAudit.run(tied, emptyMap()).untiedChapters.isEmpty())

        val viaSubArc = detail(
            story = story(),
            chapters = listOf(chapter(1, "Mira follows the ferryman across the water.")),
            subArcs = listOf(SubArc(id = 7, storyId = 1, title = "The Missing Ferryman", want = "Find the ferryman"))
        )
        assertTrue(ContinuityAudit.run(viaSubArc, emptyMap()).untiedChapters.isEmpty())
    }

    @Test
    fun untiedChapters_tiedByActiveMappedBeatButNotSkippedBeat() {
        val mapped = detail(
            chapters = listOf(chapter(1, "")),
            beats = listOf(beat(1, 0, "Hook", chapterNumber = 1, purpose = "Show Mira before the bell."))
        )
        assertTrue(ContinuityAudit.run(mapped, emptyMap()).untiedChapters.isEmpty())

        val skipped = detail(
            chapters = listOf(chapter(1, "")),
            beats = listOf(beat(1, 0, "Hook", chapterNumber = 1, purpose = "Show Mira before the bell.", skipped = true))
        )
        assertTrue(ContinuityAudit.run(skipped, emptyMap()).untiedChapters.isNotEmpty())
    }

    @Test
    fun untiedChapters_flagsOnlyTheChapterWithoutATie() {
        val report = ContinuityAudit.run(
            detail(
                story = story(arcQuestion = "Will Mira silence the bell?"),
                chapters = listOf(
                    chapter(1, "Mira climbs the tower and finds fresh rope."),
                    chapter(2, "The ferryman opens a rusted gate.")
                )
            ),
            emptyMap()
        )
        assertEquals(listOf(2), report.untiedChapters.map { it.chapterNumber })
    }

    @Test
    fun promises_unpaidWhenNoLaterChapterRepeatsEnoughWords() {
        val report = ContinuityAudit.run(
            detail(chapters = listOf(chapter(1), chapter(2))),
            mapOf(1L to "Mira looked at the sky. I will find the silver key.", 2L to "Mira waited by the river.")
        )
        assertEquals(1, report.promisesFound)
        assertEquals(0, report.paidPromises)
        assertEquals(1, report.unpaidPromises.size)
        val promise = report.unpaidPromises[0]
        assertEquals(1, promise.chapterNumber)
        assertEquals("I will find the silver key.", promise.sentence)
        assertEquals(listOf("find", "silver", "key"), promise.keywords)
    }

    @Test
    fun promises_paidOffWhenALaterChapterRepeatsHalfItsKeyWords() {
        val report = ContinuityAudit.run(
            detail(chapters = listOf(chapter(1), chapter(2))),
            mapOf(
                1L to "I will bring back the silver key.",
                2L to "Mira placed the silver key on the table."
            )
        )
        assertEquals(1, report.promisesFound)
        assertEquals(1, report.paidPromises)
        assertTrue(report.unpaidPromises.isEmpty())
    }

    @Test
    fun promises_sameChapterOrOneMatchingWordDoesNotPayOff() {
        // The matching words appear in the same chapter only.
        val sameChapter = ContinuityAudit.run(
            detail(chapters = listOf(chapter(1), chapter(2))),
            mapOf(1L to "I will find the silver key. The silver key was warm.", 2L to "Nothing else happened.")
        )
        assertEquals(1, sameChapter.unpaidPromises.size)

        // Three key words; only one is repeated, which is less than half.
        val oneMatch = ContinuityAudit.run(
            detail(chapters = listOf(chapter(1), chapter(2))),
            mapOf(1L to "I will find the silver key.", 2L to "The silver bell rang.")
        )
        assertEquals(1, oneMatch.unpaidPromises.size)
        assertEquals(listOf("find", "silver", "key"), oneMatch.unpaidPromises[0].keywords)
    }

    @Test
    fun promises_promiseInTheLastChapterIsUnpaid() {
        val report = ContinuityAudit.run(
            detail(chapters = listOf(chapter(1), chapter(2))),
            mapOf(1L to "The bell rang.", 2L to "I promise I will come back for the book.")
        )
        assertEquals(1, report.unpaidPromises.size)
        assertEquals(2, report.unpaidPromises[0].chapterNumber)
    }

    @Test
    fun promises_nothingFoundWhenThereIsNoChapterTextOrNoPromiseWords() {
        val noText = ContinuityAudit.run(detail(), emptyMap())
        assertEquals(0, noText.chaptersWithText)
        assertEquals(0, noText.promisesFound)
        assertTrue(noText.unpaidPromises.isEmpty())

        val noPromise = ContinuityAudit.run(
            detail(),
            mapOf(1L to "Mira climbed the stairs. The tower was cold.", 2L to "She opened the door.")
        )
        assertEquals(2, noPromise.chaptersWithText)
        assertEquals(0, noPromise.promisesFound)
        assertTrue(noPromise.unpaidPromises.isEmpty())
    }

    @Test
    fun promiseDetection_readsCommitmentWordsAndIgnoresOrdinaryNarration() {
        assertTrue(ContinuityAudit.looksLikePromise("I promise I will return."))
        assertTrue(ContinuityAudit.looksLikePromise("Mira swore to guard the key."))
        assertTrue(ContinuityAudit.looksLikePromise("You must wait for me."))
        assertTrue(ContinuityAudit.looksLikePromise("One day she would see the sea."))
        assertFalse(ContinuityAudit.looksLikePromise("Mira climbed the stairs."))
        assertFalse(ContinuityAudit.looksLikePromise("The tower was cold and dark."))
    }

    @Test
    fun registeredPromise_withNoPayoffChapterIsUnpaid() {
        val promise = StoryPromise(
            id = 1,
            storyId = 1,
            text = "I will find the silver key.",
            setupChapterId = 1L
        )
        val report = ContinuityAudit.run(detail(promises = listOf(promise)), emptyMap())
        assertEquals(1, report.registeredPromises.size)
        val status = report.registeredPromises[0]
        assertEquals(1, status.setupChapter)
        assertEquals("I will find the silver key.", status.text)
        assertFalse(status.paidOff)
        assertNull(status.payoffChapter)
        assertTrue(status.message.contains("No payoff chapter is tied yet"))
    }

    @Test
    fun registeredPromise_tiedToALaterChapterIsPaidOff() {
        val promise = StoryPromise(
            id = 1,
            storyId = 1,
            text = "I will find the silver key.",
            setupChapterId = 1L,
            payoffChapterId = 2L
        )
        val report = ContinuityAudit.run(detail(promises = listOf(promise)), emptyMap())
        val status = report.registeredPromises.single()
        assertTrue(status.paidOff)
        assertEquals(2, status.payoffChapter)
        assertTrue(status.message.contains("Payoff tied to Chapter 2"))
    }

    @Test
    fun registeredPromise_payoffMustComeAfterSetup() {
        val sameChapter = StoryPromise(
            id = 1,
            storyId = 1,
            text = "I will find the silver key.",
            setupChapterId = 1L,
            payoffChapterId = 1L
        )
        val report = ContinuityAudit.run(detail(promises = listOf(sameChapter)), emptyMap())
        val status = report.registeredPromises.single()
        assertFalse(status.paidOff)
        assertNull(status.payoffChapter)
        assertTrue(status.message.contains("must come after"))
    }

    @Test
    fun registeredPromise_withMissingSetupChapterIsIgnored() {
        val promise = StoryPromise(
            id = 1,
            storyId = 1,
            text = "I will find the silver key.",
            setupChapterId = 99L
        )
        val report = ContinuityAudit.run(detail(promises = listOf(promise)), emptyMap())
        assertTrue(report.registeredPromises.isEmpty())
    }

    @Test
    fun keywords_dropStopWordsAndUseSimpleStems() {
        assertEquals(listOf("find", "silver", "key"), ContinuityAudit.keywords("I will find the silver key."))
        assertEquals(listOf("climb", "tower", "rope"), ContinuityAudit.keywords("She climbs the towers with ropes."))
    }
}
