package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.TryFailAttempt
import com.mangotini.storyforge.data.TryFailGoal
import com.mangotini.storyforge.data.TryFailOutcomes

/** Counts for one goal's try-fail cycle. */
data class TryFailSummary(
    val tries: Int,
    val fails: Int,
    val failsBeforeWin: Int,
    val hasWin: Boolean,
    val wonTooEasily: Boolean
)

/**
 * Pure try-fail cycle logic. A goal is tracked with its tries in order and each outcome
 * (Fail, Partial, or Win). The app counts the fails before the first win and flags a goal
 * that is won after fewer than [MIN_FAILS_BEFORE_WIN] failed tries.
 */
object TryFailCycles {

    const val MIN_FAILS_BEFORE_WIN = 2

    fun isWin(attempt: TryFailAttempt): Boolean =
        attempt.outcome.trim().equals(TryFailOutcomes.WIN, ignoreCase = true)

    /** Attempts for [goalId], in recorded order. */
    fun attemptsFor(goalId: Long, allAttempts: List<TryFailAttempt>): List<TryFailAttempt> =
        allAttempts.filter { it.goalId == goalId }.sortedWith(compareBy({ it.position }, { it.id }))

    fun summarize(goal: TryFailGoal, allAttempts: List<TryFailAttempt>): TryFailSummary {
        val ordered = attemptsFor(goal.id, allAttempts)
        val winIndex = ordered.indexOfFirst { isWin(it) }
        val hasWin = winIndex >= 0
        val failsBeforeWin = if (hasWin) winIndex else 0
        val fails = ordered.count { !isWin(it) }
        return TryFailSummary(
            tries = ordered.size,
            fails = fails,
            failsBeforeWin = failsBeforeWin,
            hasWin = hasWin,
            wonTooEasily = hasWin && failsBeforeWin < MIN_FAILS_BEFORE_WIN
        )
    }

    /** One plain-English line that says how many fails sit before the win. */
    fun summaryLine(summary: TryFailSummary): String = when {
        summary.tries == 0 -> "No tries yet."
        summary.hasWin -> {
            val failsLabel = if (summary.failsBeforeWin == 1) "1 fail" else "${summary.failsBeforeWin} fails"
            val triesLabel = if (summary.tries == 1) "1 try" else "${summary.tries} tries"
            "$failsLabel before the win · $triesLabel"
        }
        else -> {
            val failsLabel = if (summary.fails == 1) "1 fail" else "${summary.fails} fails"
            val triesLabel = if (summary.tries == 1) "1 try" else "${summary.tries} tries"
            "$failsLabel so far · $triesLabel · goal not won yet"
        }
    }

    /** Plain warning when a goal is won too easily, or null when it is not. */
    fun tooEasyWarning(summary: TryFailSummary): String? {
        if (!summary.wonTooEasily) return null
        val n = summary.failsBeforeWin
        val failWord = if (n == 1) "fail" else "fails"
        return "Won too easily: only $n $failWord before the win. Add at least $MIN_FAILS_BEFORE_WIN failed tries before the goal is won."
    }
}
