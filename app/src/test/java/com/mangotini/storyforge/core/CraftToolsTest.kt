package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.ScenePlan
import com.mangotini.storyforge.data.TryFailAttempt
import com.mangotini.storyforge.data.TryFailGoal
import com.mangotini.storyforge.data.TryFailOutcomes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CraftToolsTest {

    private fun attempt(id: Long, position: Int, outcome: String, goalId: Long = 1, chapterId: Long? = null) =
        TryFailAttempt(
            id = id,
            goalId = goalId,
            storyId = 1,
            position = position,
            chapterId = chapterId,
            attempt = "Try $id",
            outcome = outcome
        )

    private val goal = TryFailGoal(id = 1, storyId = 1, title = "Find the silver key")

    @Test
    fun sceneSequelTemplateHasTheSixPartsInOrder() {
        assertEquals(
            listOf(
                "Scene goal",
                "Scene conflict",
                "Scene setback",
                "Sequel reaction",
                "Sequel dilemma",
                "Sequel decision"
            ),
            SceneSequelTemplate.parts.map { it.label }
        )
        assertTrue(SceneSequelTemplate.parts.all { it.prompt.length >= 20 })
    }

    @Test
    fun scenePlanEmptinessAndFilledCountFollowTheSixParts() {
        val empty = ScenePlan(storyId = 1, chapterId = 2)
        assertTrue(SceneSequelTemplate.isEmpty(empty))
        assertEquals(0, SceneSequelTemplate.filledCount(empty))

        val partial = empty.copy(sceneGoal = "Reach the bell rope", sequelDecision = "Climb without a rope")
        assertFalse(SceneSequelTemplate.isEmpty(partial))
        assertEquals(2, SceneSequelTemplate.filledCount(partial))
    }

    @Test
    fun tryFail_flagsAGoalWonOnTheFirstTry() {
        val summary = TryFailCycles.summarize(goal, listOf(attempt(1, 0, TryFailOutcomes.WIN)))
        assertEquals(1, summary.tries)
        assertEquals(0, summary.fails)
        assertEquals(0, summary.failsBeforeWin)
        assertTrue(summary.hasWin)
        assertTrue(summary.wonTooEasily)
        assertEquals("1 try", "1 try")
        assertTrue(TryFailCycles.summaryLine(summary).contains("0 fails before the win"))
        assertTrue(TryFailCycles.tooEasyWarning(summary)!!.contains("Won too easily"))
    }

    @Test
    fun tryFail_flagsAGoalWonAfterOnlyOneFail() {
        val summary = TryFailCycles.summarize(
            goal,
            listOf(
                attempt(1, 0, TryFailOutcomes.FAIL),
                attempt(2, 1, TryFailOutcomes.WIN)
            )
        )
        assertEquals(2, summary.tries)
        assertEquals(1, summary.failsBeforeWin)
        assertTrue(summary.wonTooEasily)
        assertTrue(TryFailCycles.summaryLine(summary).contains("1 fail before the win"))
        assertTrue(TryFailCycles.tooEasyWarning(summary)!!.contains("only 1 fail before the win"))
    }

    @Test
    fun tryFail_doesNotFlagAGoalWonAfterTwoOrMoreFails() {
        val summary = TryFailCycles.summarize(
            goal,
            listOf(
                attempt(1, 0, TryFailOutcomes.FAIL),
                attempt(2, 1, TryFailOutcomes.PARTIAL),
                attempt(3, 2, TryFailOutcomes.WIN)
            )
        )
        assertEquals(3, summary.tries)
        assertEquals(2, summary.fails)
        assertEquals(2, summary.failsBeforeWin)
        assertTrue(summary.hasWin)
        assertFalse(summary.wonTooEasily)
        assertTrue(TryFailCycles.summaryLine(summary).contains("2 fails before the win"))
        assertNull(TryFailCycles.tooEasyWarning(summary))
    }

    @Test
    fun tryFail_goalNotWonYetIsNotFlaggedAndCountsFailsSoFar() {
        val summary = TryFailCycles.summarize(
            goal,
            listOf(
                attempt(1, 0, TryFailOutcomes.FAIL),
                attempt(2, 1, TryFailOutcomes.PARTIAL)
            )
        )
        assertEquals(2, summary.tries)
        assertEquals(2, summary.fails)
        assertEquals(0, summary.failsBeforeWin)
        assertFalse(summary.hasWin)
        assertFalse(summary.wonTooEasily)
        assertTrue(TryFailCycles.summaryLine(summary).contains("goal not won yet"))
        assertNull(TryFailCycles.tooEasyWarning(summary))
    }

    @Test
    fun tryFail_noTriesAndAttemptsForOtherGoals() {
        val empty = TryFailCycles.summarize(goal, emptyList())
        assertEquals(0, empty.tries)
        assertEquals("No tries yet.", TryFailCycles.summaryLine(empty))
        assertFalse(empty.wonTooEasily)

        val mixed = listOf(
            attempt(3, 2, TryFailOutcomes.WIN, goalId = 1),
            attempt(1, 0, TryFailOutcomes.FAIL, goalId = 1),
            attempt(2, 1, TryFailOutcomes.FAIL, goalId = 1),
            attempt(9, 0, TryFailOutcomes.WIN, goalId = 2)
        )
        val ordered = TryFailCycles.attemptsFor(1, mixed)
        assertEquals(listOf(1L, 2L, 3L), ordered.map { it.id })
        val summary = TryFailCycles.summarize(goal, mixed)
        assertEquals(2, summary.failsBeforeWin)
        assertFalse(summary.wonTooEasily)
    }
}
