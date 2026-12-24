package com.mangotini.storyforge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mangotini.storyforge.AppContainer
import com.mangotini.storyforge.core.TryFailCycles
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.TryFailAttempt
import com.mangotini.storyforge.data.TryFailGoal
import com.mangotini.storyforge.data.TryFailOutcomes

/**
 * Try-fail cycle tracker. Each goal holds its tries in order with an outcome (Fail, Partial,
 * or Win). The card counts the fails before the win and shows a plain warning when a goal
 * is won too easily.
 */
@Composable
fun TryFailScreen(
    container: AppContainer,
    storyId: Long,
    onBack: () -> Unit
) {
    val viewModel: StoryViewModel = viewModel(
        key = "story-$storyId",
        factory = viewModelFactory {
            initializer { StoryViewModel(container.storyRepository, container.aiService, storyId) }
        }
    )
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var showGoalDialog by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<TryFailGoal?>(null) }
    var attemptGoal by remember { mutableStateOf<TryFailGoal?>(null) }
    var editingAttempt by remember { mutableStateOf<TryFailAttempt?>(null) }

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = "Try-fail cycles",
                subtitle = detail?.story?.title ?: "Tries, fails, and wins",
                onBack = onBack
            )
        }
    ) { padding ->
        val current = detail
        if (current == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.size(12.dp))
                Text("Loading try-fail cycles…", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val goals = current.tryFailGoals.sortedWith(compareBy({ it.createdAt }, { it.id }))
            val chaptersById = current.chapters.associateBy { it.id }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).testTag("tryfail_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (message != null) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NoticeCard(
                                message!!.message,
                                NoticeTone.ERROR,
                                Modifier.weight(1f).testTag("tryfail_error")
                            )
                            TextButton(onClick = { viewModel.clearMessage() }) { Text("Dismiss") }
                        }
                    }
                }
                item {
                    SectionCard(title = "Track tries toward a goal") {
                        Text(
                            "Add a goal, then add each try in order and mark how it ends: Fail, Partial, or Win. " +
                                "The app counts how many fails sit before the win and flags a goal that is won too easily.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "A strong try-fail cycle usually needs at least ${TryFailCycles.MIN_FAILS_BEFORE_WIN} failed tries before the goal is won. " +
                                "The count is a guide, not a rule.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = {
                                editingGoal = null
                                showGoalDialog = true
                            },
                            modifier = Modifier.fillMaxWidth().testTag("tryfail_add_goal")
                        ) { Text("Add goal") }
                        Text(
                            "Goals and tries are sent in the chapter AI prompt so the assistant sees what has failed and what is still open.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (goals.isEmpty()) {
                    item {
                        Text(
                            "Nothing found. No try-fail goals yet. Add a goal to track its tries and outcomes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("tryfail_empty")
                        )
                    }
                } else {
                    itemsIndexed(goals, key = { _, goal -> goal.id }) { index, goal ->
                        val goalAttempts = TryFailCycles.attemptsFor(goal.id, current.tryFailAttempts)
                        val summary = TryFailCycles.summarize(goal, current.tryFailAttempts)
                        val warning = TryFailCycles.tooEasyWarning(summary)
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tryfail_goal_$index")
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        goal.title.trim().ifBlank { "Untitled goal" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            editingGoal = goal
                                            showGoalDialog = true
                                        },
                                        modifier = Modifier.testTag("tryfail_goal_edit_$index")
                                    ) { Text("Edit") }
                                    TextButton(
                                        onClick = { viewModel.deleteTryFailGoal(goal.id) },
                                        modifier = Modifier.testTag("tryfail_goal_delete_$index")
                                    ) { Text("Delete") }
                                }
                                Text(
                                    TryFailCycles.summaryLine(summary),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.testTag("tryfail_summary_$index")
                                )
                                if (warning != null) {
                                    NoticeCard(
                                        warning,
                                        NoticeTone.WARNING,
                                        Modifier.testTag("tryfail_too_easy_$index")
                                    )
                                }
                                goalAttempts.forEachIndexed { attemptIndex, attempt ->
                                    val chapterNumber = attempt.chapterId?.let { chaptersById[it]?.number }
                                    val where = if (chapterNumber != null) "Chapter $chapterNumber · " else ""
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "$where${attempt.attempt.trim()} — ${attempt.outcome.trim().ifBlank { TryFailOutcomes.FAIL }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("tryfail_attempt_${index}_$attemptIndex")
                                        )
                                        TextButton(
                                            onClick = {
                                                attemptGoal = goal
                                                editingAttempt = attempt
                                            },
                                            modifier = Modifier.testTag("tryfail_attempt_edit_${index}_$attemptIndex")
                                        ) { Text("Edit") }
                                        TextButton(
                                            onClick = { viewModel.deleteTryFailAttempt(attempt.id) },
                                            modifier = Modifier.testTag("tryfail_attempt_delete_${index}_$attemptIndex")
                                        ) { Text("Remove") }
                                    }
                                }
                                if (goalAttempts.isEmpty()) {
                                    Text(
                                        "No tries yet. Add the first try and its outcome.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        attemptGoal = goal
                                        editingAttempt = null
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("tryfail_attempt_add_$index")
                                ) { Text("Add try") }
                            }
                        }
                    }
                }
            }

            if (showGoalDialog) {
                val base = editingGoal
                GoalDialog(
                    goal = base,
                    onDismiss = {
                        showGoalDialog = false
                        editingGoal = null
                    },
                    onSave = { title ->
                        val saved = base?.copy(title = title) ?: TryFailGoal(storyId = storyId, title = title)
                        viewModel.saveTryFailGoal(saved)
                        showGoalDialog = false
                        editingGoal = null
                    }
                )
            }

            val goalForAttempt = attemptGoal
            if (goalForAttempt != null) {
                AttemptDialog(
                    goal = goalForAttempt,
                    attempt = editingAttempt,
                    storyId = storyId,
                    chapters = current.chapters,
                    onDismiss = {
                        attemptGoal = null
                        editingAttempt = null
                    },
                    onSave = { saved ->
                        viewModel.saveTryFailAttempt(saved)
                        attemptGoal = null
                        editingAttempt = null
                    }
                )
            }
        }
    }
}

@Composable
private fun GoalDialog(
    goal: TryFailGoal?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var title by remember(goal?.id) { mutableStateOf(goal?.title ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(
        title = if (goal == null) "Add try-fail goal" else "Edit goal",
        onDismiss = onDismiss,
        onSave = {
            if (title.isBlank()) {
                error = "Write the goal the character is trying to reach."
            } else {
                error = null
                onSave(title.trim())
            }
        },
        saveLabel = "Save goal",
        error = error?.let { UiError(it) },
        saveTestTag = "tryfail_goal_save"
    ) {
        LabeledField(
            value = title,
            onValueChange = { title = it; error = null },
            label = "Goal (required)",
            placeholder = "e.g. Find the silver key",
            singleLine = false,
            minLines = 2,
            testTag = "tryfail_goal_input"
        )
        Text(
            "Track the tries toward this goal on the goal card. Each try gets one outcome: Fail, Partial, or Win.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttemptDialog(
    goal: TryFailGoal,
    attempt: TryFailAttempt?,
    storyId: Long,
    chapters: List<Chapter>,
    onDismiss: () -> Unit,
    onSave: (TryFailAttempt) -> Unit
) {
    val orderedChapters = chapters.sortedBy { it.number }
    var chapterId by remember(attempt?.id) { mutableStateOf(attempt?.chapterId) }
    var text by remember(attempt?.id) { mutableStateOf(attempt?.attempt ?: "") }
    var outcome by remember(attempt?.id) {
        mutableStateOf(attempt?.outcome?.takeIf { it in TryFailOutcomes.ALL } ?: TryFailOutcomes.FAIL)
    }
    var error by remember { mutableStateOf<String?>(null) }

    FormDialog(
        title = if (attempt == null) "Add try" else "Edit try",
        onDismiss = onDismiss,
        onSave = {
            if (text.isBlank()) {
                error = "Write what the character tries."
            } else if (outcome !in TryFailOutcomes.ALL) {
                error = "Choose an outcome: Fail, Partial, or Win."
            } else {
                error = null
                val saved = attempt?.copy(
                    chapterId = chapterId,
                    attempt = text.trim(),
                    outcome = outcome
                ) ?: TryFailAttempt(
                    goalId = goal.id,
                    storyId = storyId,
                    chapterId = chapterId,
                    attempt = text.trim(),
                    outcome = outcome
                )
                onSave(saved)
            }
        },
        saveLabel = "Save try",
        error = error?.let { UiError(it) },
        saveTestTag = "attempt_save"
    ) {
        Text(
            "Goal: ${goal.title.trim()}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.secondary
        )
        LabeledField(
            value = text,
            onValueChange = { text = it; error = null },
            label = "What the character tries (required)",
            placeholder = "e.g. Ask the ferryman for the key",
            singleLine = false,
            minLines = 2,
            testTag = "attempt_text"
        )
        Text("Outcome", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            TryFailOutcomes.ALL.forEach { option ->
                FilterChip(
                    selected = outcome == option,
                    onClick = { outcome = option; error = null },
                    label = { Text(option) },
                    modifier = Modifier.testTag("attempt_outcome_${option.lowercase()}")
                )
            }
        }
        Text("Chapter (optional)", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FilterChip(
                selected = chapterId == null,
                onClick = { chapterId = null },
                label = { Text("No chapter") },
                modifier = Modifier.testTag("attempt_chapter_none")
            )
            orderedChapters.forEach { chapter ->
                FilterChip(
                    selected = chapterId == chapter.id,
                    onClick = { chapterId = chapter.id },
                    label = { Text("Chapter ${chapter.number}") },
                    modifier = Modifier.testTag("attempt_chapter_${chapter.number}")
                )
            }
        }
    }
}
