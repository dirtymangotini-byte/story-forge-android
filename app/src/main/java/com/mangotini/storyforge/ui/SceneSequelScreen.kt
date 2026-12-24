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
import com.mangotini.storyforge.core.SceneSequelTemplate
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.ScenePlan

/**
 * Scene and sequel planner. Each plan belongs to a chapter (and an optional named scene)
 * and uses the six-part template: scene goal, conflict, setback; sequel reaction, dilemma,
 * decision.
 */
@Composable
fun SceneSequelScreen(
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
    var showDialog by remember { mutableStateOf(false) }
    var editingPlan by remember { mutableStateOf<ScenePlan?>(null) }

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = "Scene & sequel",
                subtitle = detail?.story?.title ?: "Plan a chapter or scene",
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
                Text("Loading scene and sequel plans…", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val chaptersById = current.chapters.associateBy { it.id }
            val orderedPlans = current.scenePlans.sortedWith(
                compareBy(
                    { chaptersById[it.chapterId]?.number ?: Int.MAX_VALUE },
                    { it.position },
                    { it.id }
                )
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).testTag("scene_sequel_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (message != null) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NoticeCard(
                                message!!.message,
                                NoticeTone.ERROR,
                                Modifier.weight(1f).testTag("scene_error")
                            )
                            TextButton(onClick = { viewModel.clearMessage() }) { Text("Dismiss") }
                        }
                    }
                }
                item {
                    SectionCard(title = "Scene and sequel template") {
                        Text(
                            "Use this template to plan a chapter or a single scene.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Scene: goal, conflict, setback. Sequel: reaction, dilemma, decision.",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        SceneSequelTemplate.parts.forEach { part ->
                            Text(
                                "• ${part.label}: ${part.prompt}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                editingPlan = null
                                showDialog = true
                            },
                            enabled = current.chapters.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().testTag("scene_add")
                        ) { Text("Add scene & sequel") }
                        if (current.chapters.isEmpty()) {
                            Text(
                                "No chapters yet. Add a chapter in the Chapters tab first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("scene_no_chapters")
                            )
                        }
                        Text(
                            "The plan for a chapter is sent in that chapter's AI prompt so the assistant follows the scene and sequel.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (orderedPlans.isEmpty()) {
                    item {
                        Text(
                            "No scene and sequel plans yet. Add one to plan a chapter or scene.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("scene_empty")
                        )
                    }
                } else {
                    itemsIndexed(orderedPlans, key = { _, plan -> plan.id }) { index, plan ->
                        val chapter = chaptersById[plan.chapterId]
                        val chapterLabel = if (chapter != null) "Chapter ${chapter.number}" else "Chapter"
                        ScenePlanCard(
                            index = index,
                            plan = plan,
                            chapterLabel = chapterLabel,
                            onEdit = {
                                editingPlan = plan
                                showDialog = true
                            },
                            onDelete = { viewModel.deleteScenePlan(plan.id) }
                        )
                    }
                }
            }

            if (showDialog) {
                val base = editingPlan
                SceneSequelDialog(
                    plan = base,
                    storyId = storyId,
                    chapters = current.chapters,
                    onDismiss = {
                        showDialog = false
                        editingPlan = null
                    },
                    onSave = { saved ->
                        viewModel.saveScenePlan(saved)
                        showDialog = false
                        editingPlan = null
                    }
                )
            }
        }
    }
}

@Composable
private fun ScenePlanCard(
    index: Int,
    plan: ScenePlan,
    chapterLabel: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val values = SceneSequelTemplate.values(plan)
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scene_card_$index")
            .semantics(mergeDescendants = true) {}
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "$chapterLabel" + if (plan.title.trim().isNotBlank()) " · ${plan.title.trim()}" else " · Scene",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            SceneSequelTemplate.parts.forEachIndexed { i, part ->
                if (values[i].isNotBlank()) {
                    Text(
                        "${part.label}: ${values[i]}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            Text(
                "${SceneSequelTemplate.filledCount(plan)} of 6 template parts filled",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("scene_edit_$index")
                ) { Text("Edit") }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("scene_delete_$index")
                ) { Text("Delete") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SceneSequelDialog(
    plan: ScenePlan?,
    storyId: Long,
    chapters: List<Chapter>,
    onDismiss: () -> Unit,
    onSave: (ScenePlan) -> Unit
) {
    val orderedChapters = chapters.sortedBy { it.number }
    var chapterId by remember(plan?.id) {
        mutableStateOf(plan?.chapterId ?: orderedChapters.firstOrNull()?.id)
    }
    var title by remember(plan?.id) { mutableStateOf(plan?.title ?: "") }
    var goal by remember(plan?.id) { mutableStateOf(plan?.sceneGoal ?: "") }
    var conflict by remember(plan?.id) { mutableStateOf(plan?.sceneConflict ?: "") }
    var setback by remember(plan?.id) { mutableStateOf(plan?.sceneSetback ?: "") }
    var reaction by remember(plan?.id) { mutableStateOf(plan?.sequelReaction ?: "") }
    var dilemma by remember(plan?.id) { mutableStateOf(plan?.sequelDilemma ?: "") }
    var decision by remember(plan?.id) { mutableStateOf(plan?.sequelDecision ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val chosenChapter = chapterId
        if (chosenChapter == null) {
            error = "Add a chapter first, then plan its scene and sequel."
            return
        }
        val candidate = plan?.copy(
            chapterId = chosenChapter,
            title = title.trim(),
            sceneGoal = goal.trim(),
            sceneConflict = conflict.trim(),
            sceneSetback = setback.trim(),
            sequelReaction = reaction.trim(),
            sequelDilemma = dilemma.trim(),
            sequelDecision = decision.trim()
        ) ?: ScenePlan(
            storyId = storyId,
            chapterId = chosenChapter,
            title = title.trim(),
            sceneGoal = goal.trim(),
            sceneConflict = conflict.trim(),
            sceneSetback = setback.trim(),
            sequelReaction = reaction.trim(),
            sequelDilemma = dilemma.trim(),
            sequelDecision = decision.trim()
        )
        if (SceneSequelTemplate.isEmpty(candidate)) {
            error = "Fill in at least one part of the scene or sequel plan."
            return
        }
        error = null
        onSave(candidate)
    }

    FormDialog(
        title = if (plan == null) "Scene & sequel template" else "Edit scene & sequel",
        onDismiss = onDismiss,
        onSave = { save() },
        saveLabel = "Save plan",
        error = error?.let { UiError(it) },
        saveTestTag = "scene_save"
    ) {
        Text(
            "Choose the chapter this plan belongs to, then fill in the scene and sequel parts. Blank parts are skipped.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("Chapter", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            orderedChapters.forEach { chapter ->
                FilterChip(
                    selected = chapterId == chapter.id,
                    onClick = { chapterId = chapter.id; error = null },
                    label = {
                        Text(
                            "Chapter ${chapter.number}" +
                                if (chapter.title.isNotBlank()) ": ${chapter.title.trim()}" else ""
                        )
                    },
                    modifier = Modifier.testTag("scene_chapter_${chapter.number}")
                )
            }
        }
        LabeledField(
            value = title,
            onValueChange = { title = it },
            label = "Scene title (optional)",
            placeholder = "e.g. The locked tower",
            testTag = "scene_title_input"
        )
        LabeledField(
            value = goal,
            onValueChange = { goal = it; error = null },
            label = "Scene goal",
            placeholder = "What does the point-of-view character want here?",
            singleLine = false,
            minLines = 2,
            testTag = "scene_goal_input"
        )
        LabeledField(
            value = conflict,
            onValueChange = { conflict = it; error = null },
            label = "Scene conflict",
            placeholder = "What stands in the way?",
            singleLine = false,
            minLines = 2,
            testTag = "scene_conflict_input"
        )
        LabeledField(
            value = setback,
            onValueChange = { setback = it; error = null },
            label = "Scene setback",
            placeholder = "How does the try end badly?",
            singleLine = false,
            minLines = 2,
            testTag = "scene_setback_input"
        )
        LabeledField(
            value = reaction,
            onValueChange = { reaction = it; error = null },
            label = "Sequel reaction",
            placeholder = "How does the character feel and react?",
            singleLine = false,
            minLines = 2,
            testTag = "sequel_reaction_input"
        )
        LabeledField(
            value = dilemma,
            onValueChange = { dilemma = it; error = null },
            label = "Sequel dilemma",
            placeholder = "What choice does the character face, and what does each option cost?",
            singleLine = false,
            minLines = 2,
            testTag = "sequel_dilemma_input"
        )
        LabeledField(
            value = decision,
            onValueChange = { decision = it; error = null },
            label = "Sequel decision",
            placeholder = "What does the character decide to do next?",
            singleLine = false,
            minLines = 2,
            testTag = "sequel_decision_input"
        )
        Text(
            "Scene and sequel template from Dwight V. Swain, Techniques of the Selling Writer (1965).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
