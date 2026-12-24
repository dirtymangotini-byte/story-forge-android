package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.CharacterEntity
import com.mangotini.storyforge.data.ContinuityEntry
import com.mangotini.storyforge.data.PlaceEntity
import com.mangotini.storyforge.data.ScenePlan
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryPromise
import com.mangotini.storyforge.data.SubArc
import com.mangotini.storyforge.data.TryFailAttempt
import com.mangotini.storyforge.data.TryFailGoal
import com.mangotini.storyforge.data.TryFailOutcomes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextBuilderTest {

    private val story = Story(
        id = 1,
        title = "The Bell Below",
        premise = "A drowned bell rings from under the reservoir.",
        genre = "Fantasy",
        tone = "Mysterious",
        pov = "Third limited",
        tense = "Past",
        setting = "A hill village",
        structure = "Three-Act",
        targetChapters = 12,
        wordsPerChapter = 2500,
        arcQuestion = "Will Mira silence the bell?",
        arcWant = "To save the village",
        arcNeed = "To forgive her father",
        arcTheme = "Truth costs comfort",
        arcPromisedFeeling = "Bittersweet hope",
        arcMustBeTrue = "Mira chooses the village over revenge",
        summary = "Mira heard the bell. The water rose overnight."
    )

    private val subArc = SubArc(
        id = 10,
        storyId = 1,
        kind = "Mystery",
        title = "The Bell Mystery",
        want = "Find who rings the bell",
        obstacle = "The locked tower",
        startState = "The tower is locked",
        targetEndState = "The ringer is exposed",
        startChapter = 1,
        endChapter = 8
    )

    private fun chapter(purpose: String = "Mira climbs the tower and finds fresh rope.", steer: String = "Keep the tension quiet.") =
        Chapter(
            id = 2,
            storyId = 1,
            number = 2,
            title = "Fresh Rope",
            pov = "Mira",
            place = "The Old Tower",
            cast = "Mira, Tom",
            purpose = purpose,
            beats = "Climb the stairs.\nFind the rope.\nHear footsteps.",
            targetWords = 800,
            subArcIds = "10,10,999",
            steer = steer
        )

    private val mira = CharacterEntity(
        id = 1, storyId = 1, name = "Mira", role = "Protagonist",
        description = "A clockmaker with steady hands", want = "Save the village", need = "Forgive her father", secret = "She heard the bell as a child"
    )
    private val tom = CharacterEntity(
        id = 2, storyId = 1, name = "Tom", role = "Friend",
        description = "A ferryman with a quick grin", want = "Leave town"
    )
    private val absent = CharacterEntity(
        id = 3, storyId = 1, name = "Lord Vane", role = "Antagonist",
        description = "Owns the reservoir", alwaysInclude = false
    )
    private val tower = PlaceEntity(id = 1, storyId = 1, name = "The Old Tower", description = "Rough stone and cold air")
    private val market = PlaceEntity(id = 2, storyId = 1, name = "Market Square", description = "Mud and fish stalls")

    private val continuity = listOf(
        ContinuityEntry(id = 1, storyId = 1, kind = "Fact", text = "The tower door is locked.", createdAt = 4),
        ContinuityEntry(id = 2, storyId = 1, kind = "Object", text = "Mira carries her father's key.", createdAt = 3),
        ContinuityEntry(id = 3, storyId = 1, kind = "Fact", text = "The tower door is locked.", createdAt = 2),
        ContinuityEntry(id = 4, storyId = 1, kind = "Name", text = "The village is called Halden.", createdAt = 1)
    )

    private fun request(
        action: ChapterAction = ChapterAction.GENERATE,
        budget: Int = 8192,
        chapter: Chapter = chapter(),
        previousEnding: String = "The rope was wet. Someone had climbed down only minutes before, and the bell rope still swayed above the dark water. ".repeat(4),
        draft: String = "",
        selected: String = "",
        instruction: String = ""
    ) = ChapterPackRequest(
        story = story,
        chapter = chapter,
        allSubArcs = listOf(subArc),
        characters = listOf(mira, tom, absent),
        places = listOf(tower, market),
        continuity = continuity,
        previousChapter = Chapter(id = 1, storyId = 1, number = 1),
        previousEndingText = previousEnding,
        currentDraft = draft,
        selectedText = selected,
        rewriteInstruction = instruction,
        action = action,
        contextBudget = budget
    )

    private fun success(request: ChapterPackRequest): ContextPack {
        val outcome = ContextBuilder.buildChapterPack(request)
        assertTrue("Expected success but was $outcome", outcome is PackOutcome.Success)
        return (outcome as PackOutcome.Success).pack
    }

    @Test
    fun promptContainsRequiredBlocksInOrder() {
        val pack = success(request())
        val prompt = pack.userPrompt
        assertTrue(prompt.contains("[CURRENT TASK]"))
        assertTrue(prompt.contains("[CHAPTER TARGET]"))
        assertTrue(prompt.contains("Mira climbs the tower and finds fresh rope."))
        assertTrue(prompt.contains("[STORY GUIDE AND ARC GOALS]"))
        assertTrue(prompt.contains("Will Mira silence the bell?"))
        assertTrue(prompt.contains("[SUB-ARCS ADVANCING]"))
        assertTrue(prompt.contains("The Bell Mystery"))
        assertTrue(prompt.contains("[BIBLE ENTRIES IN PLAY]"))
        assertTrue(prompt.contains("Mira (Protagonist)"))
        assertTrue(prompt.contains("Tom (Friend)"))
        assertFalse("Absent character should not be in the in-play bible", prompt.contains("Lord Vane"))
        assertTrue(prompt.contains("The Old Tower"))
        assertFalse("Off-stage place should not be in the in-play bible", prompt.contains("Market Square"))
        assertTrue(prompt.contains("[CONTINUITY]"))
        assertTrue(prompt.contains("[STORY SO FAR]"))
        assertTrue(prompt.contains("[PREVIOUS CHAPTER ENDING (Chapter 1) — verbatim]"))
        assertTrue(prompt.contains("[ACTIVE STEER]"))
        assertTrue(prompt.contains("Keep the tension quiet."))
        val order = listOf(
            "[CURRENT TASK]", "[CHAPTER TARGET]", "[STORY GUIDE AND ARC GOALS]", "[SUB-ARCS ADVANCING]",
            "[BIBLE ENTRIES IN PLAY]", "[CONTINUITY]", "[STORY SO FAR]", "[PREVIOUS CHAPTER ENDING",
            "[ACTIVE STEER]"
        ).map { prompt.indexOf(it) }
        assertTrue("Sections should appear in the planned order: $order", order == order.sorted())
        assertEquals(1, Regex("The tower door is locked\\.").findAll(prompt).count())
        assertEquals(1, Regex("- The Bell Mystery \\(Mystery\\)").findAll(prompt).count())
    }

    @Test
    fun outputTokensReservedAndBudgetReported() {
        val pack = success(request(budget = 8192))
        assertEquals(8192, pack.contextBudget)
        assertEquals(pack.contextBudget - pack.outputTokens, pack.inputBudget)
        assertTrue(pack.outputTokens >= 300)
        assertTrue(pack.estimatedInputTokens <= pack.inputBudget)
        // 800 target words -> roughly 1160 tokens plus overhead.
        assertTrue(pack.outputTokens in 1100..1300)
    }

    @Test
    fun purposeAndArcGoalsSurviveExtremeTightBudget() {
        val longContinuity = (1..80).map { i ->
            ContinuityEntry(id = i.toLong(), storyId = 1, kind = "Fact", text = "Old fact number $i: " + "detail ".repeat(15))
        }
        val longSummary = "Earlier, many things happened. ".repeat(60)
        val longBibleChars = (1..20).map { i ->
            CharacterEntity(id = i.toLong(), storyId = 1, name = "Extra$i", description = "A talkative witness. ".repeat(20))
        }
        val req = request(budget = 1024).copy(
            story = story.copy(summary = longSummary),
            characters = listOf(mira, tom) + longBibleChars,
            continuity = longContinuity,
            previousEndingText = "ending words ".repeat(200)
        )
        val outcome = ContextBuilder.buildChapterPack(req)
        assertTrue(outcome is PackOutcome.Success)
        val pack = outcome as PackOutcome.Success
        val prompt = pack.pack.userPrompt
        assertTrue("Purpose must never be dropped", prompt.contains("Mira climbs the tower and finds fresh rope."))
        assertTrue(prompt.contains("Will Mira silence the bell?"))
        assertTrue(prompt.contains("Protagonist want: To save the village"))
        assertTrue(prompt.contains("Theme: Truth costs comfort"))
        assertTrue(pack.pack.droppedNotes.isNotEmpty())
        assertTrue(prompt.contains("[ACTIVE STEER]"))
    }

    @Test
    fun trimmingDropsOldContinuityAndSummaryBeforeFailing() {
        val continuityMany = (1..12).map { i ->
            ContinuityEntry(id = i.toLong(), storyId = 1, kind = "Fact", text = "Continuity entry $i " + "padding ".repeat(25), createdAt = i.toLong())
        }
        val bigSummary = "Summary sentence with plenty of detail. ".repeat(40)
        // Pick a budget that fits required text but not all optional context.
        val fullReq = request(budget = 8192).copy(continuity = continuityMany, story = story.copy(summary = bigSummary))
        val fullPack = success(fullReq)
        val requiredOnlyBudget = fullPack.estimatedInputTokens / 2 + 1200
        var chosen: PackOutcome? = null
        var budget = 1100
        while (budget <= 6000 && chosen == null) {
            val outcome = ContextBuilder.buildChapterPack(fullReq.copy(contextBudget = budget))
            if (outcome is PackOutcome.Success && outcome.pack.droppedNotes.isNotEmpty()) chosen = outcome
            budget += 100
        }
        assertTrue("Expected a trimmed pack at some budget", chosen is PackOutcome.Success)
        val pack = (chosen as PackOutcome.Success).pack
        assertTrue(pack.estimatedInputTokens <= pack.inputBudget)
        assertTrue(pack.droppedNotes.any { it.contains("continuity") } || pack.droppedNotes.any { it.contains("story so far") } || pack.droppedNotes.any { it.contains("Bible") || it.contains("bible") || it.contains("ending") })
        assertTrue(pack.userPrompt.contains("Mira climbs the tower and finds fresh rope."))
        assertTrue(pack.userPrompt.contains("Will Mira silence the bell?"))
    }

    @Test
    fun requiredContentTooLargeFailsPlainly() {
        val hugeDraft = "The chapter continued with a very long paragraph of prose. ".repeat(300)
        val outcome = ContextBuilder.buildChapterPack(
            request(action = ChapterAction.CONTINUE, budget = 1024, draft = hugeDraft)
        )
        assertTrue(outcome is PackOutcome.Failure)
        val message = (outcome as PackOutcome.Failure).message
        assertTrue(message.contains("required parts"))
        assertTrue(message.contains("Raise the context budget"))
    }

    @Test
    fun continueAndRewriteIncludeDraftAndSelection() {
        val draft = "Mira pushed the door. It did not move."
        val cont = success(request(action = ChapterAction.CONTINUE, draft = draft))
        assertTrue(cont.userPrompt.contains("[CURRENT CHAPTER DRAFT — continue from its end, do not repeat it]"))
        assertTrue(cont.userPrompt.contains(draft))
        assertTrue(cont.userPrompt.contains("Continue chapter 2"))
        assertTrue(cont.userPrompt.contains("more words"))

        val sel = "It did not move."
        val rewrite = success(
            request(
                action = ChapterAction.REWRITE_SELECTION,
                draft = draft,
                selected = sel,
                instruction = "Make it tenser."
            )
        )
        assertTrue(rewrite.systemPrompt.contains("Rewrite only the selected passage"))
        assertTrue(rewrite.userPrompt.contains("[SELECTED PASSAGE TO REWRITE — return only its replacement]"))
        assertTrue(rewrite.userPrompt.contains(sel))
        assertTrue(rewrite.userPrompt.contains("Make it tenser."))
        assertTrue(rewrite.userPrompt.contains("[CURRENT CHAPTER DRAFT — context for the rewrite]"))
    }

    @Test
    fun dedupeAndMissingBibleHandled() {
        val req = request(chapter = chapter(purpose = "Mira waits alone.")).copy(
            characters = emptyList(),
            places = emptyList(),
            continuity = continuity + ContinuityEntry(id = 9, storyId = 1, text = "The tower door is locked."),
            allSubArcs = emptyList()
        )
        val pack = success(req)
        assertFalse(pack.userPrompt.contains("[BIBLE ENTRIES IN PLAY]"))
        assertFalse(pack.userPrompt.contains("[SUB-ARCS ADVANCING]"))
        assertTrue(pack.userPrompt.contains("Sub-arcs advancing: (none selected)"))
        assertEquals(1, Regex("The tower door is locked\\.").findAll(pack.userPrompt).count())
    }

    @Test
    fun mappedBeatPurposeIsUsedWhenChapterPurposeIsBlank() {
        val beats = listOf(
            Beat(
                id = 1,
                storyId = 1,
                position = 0,
                title = "Midpoint",
                purpose = "A reversal changes what Mira wants.",
                chapterNumber = 2
            )
        )
        val req = request(chapter = chapter(purpose = "")).copy(beats = beats)
        val pack = success(req)
        assertTrue(
            "Mapped beat purpose should be the chapter purpose",
            pack.userPrompt.contains("Purpose (must happen, from beat sheet beat \"Midpoint\"): A reversal changes what Mira wants.")
        )
        assertTrue(
            pack.userPrompt.contains("Beat sheet beats for this chapter: \"Midpoint\" — A reversal changes what Mira wants.")
        )

        // A skipped beat is ignored by the purpose check and is not sent to the model.
        val skippedReq = request(chapter = chapter(purpose = "")).copy(beats = beats.map { it.copy(isSkipped = true) })
        val skipped = success(skippedReq)
        assertTrue(skipped.userPrompt.contains("Purpose (must happen): (not set)"))
        assertFalse(skipped.userPrompt.contains("A reversal changes what Mira wants."))
    }

    @Test
    fun craftToolsAreIncludedInTheChapterPrompt() {
        val scene = ScenePlan(
            id = 1,
            storyId = 1,
            chapterId = 2,
            title = "The locked tower",
            sceneGoal = "Reach the bell rope",
            sceneConflict = "The stairs crumble",
            sceneSetback = "The rope snaps",
            sequelReaction = "Mira freezes",
            sequelDilemma = "Climb without rope or retreat",
            sequelDecision = "She searches for another way up"
        )
        val otherScene = scene.copy(id = 2, chapterId = 1, title = "Another chapter scene", sceneGoal = "Wrong chapter goal")
        val goal = TryFailGoal(id = 1, storyId = 1, title = "Find the silver key")
        val attempts = listOf(
            TryFailAttempt(id = 1, goalId = 1, storyId = 1, position = 0, chapterId = 2, attempt = "Ask the ferryman", outcome = TryFailOutcomes.FAIL),
            TryFailAttempt(id = 2, goalId = 1, storyId = 1, position = 1, chapterId = 2, attempt = "Search the tower", outcome = TryFailOutcomes.FAIL),
            TryFailAttempt(id = 3, goalId = 1, storyId = 1, position = 2, chapterId = 2, attempt = "Trade the watch", outcome = TryFailOutcomes.WIN)
        )
        val promise = StoryPromise(
            id = 1,
            storyId = 1,
            text = "I will find the silver key.",
            setupChapterId = 1L,
            payoffChapterId = 2L
        )
        val futurePromise = StoryPromise(
            id = 2,
            storyId = 1,
            text = "Later I will climb the north wall.",
            setupChapterId = 3L
        )
        val req = request().copy(
            scenePlans = listOf(scene, otherScene),
            tryFailGoals = listOf(goal),
            tryFailAttempts = attempts,
            promises = listOf(promise, futurePromise),
            allChapters = listOf(
                Chapter(id = 1, storyId = 1, number = 1),
                chapter(),
                Chapter(id = 3, storyId = 1, number = 3)
            )
        )
        val pack = success(req)
        val prompt = pack.userPrompt
        assertTrue(prompt.contains("[SCENE AND SEQUEL PLAN FOR THIS CHAPTER]"))
        assertTrue(prompt.contains("The locked tower"))
        assertTrue(prompt.contains("Scene goal: Reach the bell rope"))
        assertTrue(prompt.contains("Scene conflict: The stairs crumble"))
        assertTrue(prompt.contains("Scene setback: The rope snaps"))
        assertTrue(prompt.contains("Sequel reaction: Mira freezes"))
        assertTrue(prompt.contains("Sequel dilemma: Climb without rope or retreat"))
        assertTrue(prompt.contains("Sequel decision: She searches for another way up"))
        assertFalse("A scene plan for another chapter is not sent", prompt.contains("Wrong chapter goal"))
        assertTrue(prompt.contains("[TRY-FAIL CYCLES]"))
        assertTrue(prompt.contains("Find the silver key"))
        assertTrue(prompt.contains("2 fails before the win"))
        assertTrue(prompt.contains("Try 1 (Chapter 2): Ask the ferryman — Fail"))
        assertTrue(prompt.contains("Try 3 (Chapter 2): Trade the watch — Win"))
        assertTrue(prompt.contains("[PROMISE AND PAYOFF REGISTER]"))
        assertTrue(prompt.contains("Promise set up in Chapter 1: \"I will find the silver key.\" — payoff tied to Chapter 2"))
        assertFalse("A promise set up later is not sent early", prompt.contains("north wall"))
        assertTrue(pack.systemPrompt.contains("scene and sequel plans"))
        assertTrue(pack.systemPrompt.contains("try-fail cycles"))
        assertTrue(pack.systemPrompt.contains("promise and payoff register"))
        assertTrue(pack.sectionsIncluded.contains("[SCENE AND SEQUEL PLAN FOR THIS CHAPTER]"))
        assertTrue(pack.sectionsIncluded.contains("[TRY-FAIL CYCLES]"))
        assertTrue(pack.sectionsIncluded.contains("[PROMISE AND PAYOFF REGISTER]"))
    }

    @Test
    fun craftToolsFlagAGoalWonTooEasily() {
        val goal = TryFailGoal(id = 1, storyId = 1, title = "Open the gate")
        val attempt = TryFailAttempt(
            id = 1,
            goalId = 1,
            storyId = 1,
            position = 0,
            chapterId = 2,
            attempt = "Push the gate",
            outcome = TryFailOutcomes.WIN
        )
        val req = request().copy(tryFailGoals = listOf(goal), tryFailAttempts = listOf(attempt))
        val pack = success(req)
        assertTrue(pack.userPrompt.contains("Goal: Open the gate — 0 fails before the win · 1 try"))
        assertTrue(pack.userPrompt.contains("Flag: Won too easily: only 0 fails before the win."))
    }

    @Test
    fun tokenEstimateIsConservativeForWordsAndChars() {
        assertTrue(TokenEstimator.estimate("") == 0)
        val text = "one two three four five six seven eight nine ten"
        assertTrue(TokenEstimator.estimate(text) >= 17)
        assertTrue(TokenEstimator.estimateRequest("sys", "user") > TokenEstimator.estimate("sys") + TokenEstimator.estimate("user"))
    }
}
