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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mangotini.storyforge.AppContainer
import com.mangotini.storyforge.core.BeatSheetOps
import com.mangotini.storyforge.core.BeatSheetTemplate
import com.mangotini.storyforge.core.StructureTemplates
import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter

@Composable
fun BeatSheetScreen(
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

    var showPicker by remember { mutableStateOf(false) }
    var pendingTemplate by remember { mutableStateOf<BeatSheetTemplate?>(null) }
    var editingBeat by remember { mutableStateOf<Beat?>(null) }
    var showBeatDialog by remember { mutableStateOf(false) }
    var assigningBeat by remember { mutableStateOf<Beat?>(null) }

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = "Beat sheet",
                subtitle = detail?.story?.title ?: "Story structure",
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
                Text("Loading beat sheet…", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val story = current.story
            val beats = current.beats.sortedWith(compareBy({ it.position }, { it.id }))
            val template = StructureTemplates.byKey(story.structure)
            val mappedCount = beats.count { !it.isSkipped && it.chapterNumber != null }

            fun chooseTemplate(chosen: BeatSheetTemplate) {
                if (beats.isNotEmpty()) {
                    pendingTemplate = chosen
                } else {
                    viewModel.applyBeatTemplate(chosen.key)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).testTag("beat_sheet_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (message != null) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NoticeCard(
                                message!!.message,
                                NoticeTone.ERROR,
                                Modifier.weight(1f).testTag("beat_error")
                            )
                            TextButton(onClick = { viewModel.clearMessage() }) { Text("Dismiss") }
                        }
                    }
                }
                item {
                    SectionCard(
                        title = "Beat sheet for this story",
                        action = {
                            if (beats.isNotEmpty()) {
                                TextButton(
                                    onClick = { showPicker = true },
                                    modifier = Modifier.testTag("beat_change_template")
                                ) { Text("Change template") }
                            }
                        }
                    ) {
                        Text(
                            template?.displayName ?: story.structure.ifBlank { "No beat sheet chosen yet" },
                            style = MaterialTheme.typography.titleMedium
                        )
                        template?.let { chosen ->
                            Text(
                                "Based on: ${chosen.source}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                chosen.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "${beats.size} beats · $mappedCount mapped to chapters",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.testTag("beat_sheet_summary")
                        )
                        Text(
                            "Rename, reorder, or skip beats. Map a beat to a chapter to show what that chapter covers and " +
                                "to use the beat's plain-English purpose in the chapter-purpose check. Skipped beats are ignored.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (beats.isEmpty()) {
                    item {
                        FilledTonalButton(
                            onClick = {
                                editingBeat = null
                                showBeatDialog = true
                            },
                            modifier = Modifier.fillMaxWidth().testTag("beat_add")
                        ) { Text("Add your own beat") }
                    }
                    item {
                        Text(
                            "No beats yet. Start from a built-in beat sheet, or add your own beats.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("beat_empty")
                        )
                    }
                    itemsIndexed(StructureTemplates.all, key = { _, item -> item.id }) { _, item ->
                        TemplateChoiceCard(
                            template = item,
                            buttonTag = "template_${item.id}",
                            onUse = { chooseTemplate(item) }
                        )
                    }
                } else {
                    item {
                        FilledTonalButton(
                            onClick = {
                                editingBeat = null
                                showBeatDialog = true
                            },
                            modifier = Modifier.fillMaxWidth().testTag("beat_add")
                        ) { Text("Add your own beat") }
                    }
                    itemsIndexed(beats, key = { _, beat -> beat.id }) { index, beat ->
                        BeatCard(
                            index = index,
                            beat = beat,
                            canMoveUp = index > 0,
                            canMoveDown = index < beats.lastIndex,
                            onEdit = {
                                editingBeat = beat
                                showBeatDialog = true
                            },
                            onMoveUp = { viewModel.moveBeat(beat.id, -1) },
                            onMoveDown = { viewModel.moveBeat(beat.id, 1) },
                            onToggleSkip = { viewModel.saveBeat(beat.copy(isSkipped = !beat.isSkipped)) },
                            onAssign = { assigningBeat = beat }
                        )
                    }
                }
            }

            if (showPicker) {
                TemplatePickerDialog(
                    currentKey = story.structure,
                    onPick = { chosen ->
                        showPicker = false
                        chooseTemplate(chosen)
                    },
                    onDismiss = { showPicker = false }
                )
            }

            pendingTemplate?.let { chosen ->
                ConfirmDialog(
                    title = "Replace beat sheet?",
                    message = "Replace all ${beats.size} current beats with \"${chosen.displayName}\" (${chosen.beats.size} beats)? " +
                        "Renamed or custom beats are lost. Chapter text is not changed.",
                    confirmLabel = "Use this beat sheet",
                    onConfirm = {
                        viewModel.applyBeatTemplate(chosen.key)
                        pendingTemplate = null
                    },
                    onDismiss = { pendingTemplate = null },
                    confirmTestTag = "confirm_replace_beats"
                )
            }

            if (showBeatDialog) {
                val base = editingBeat
                BeatEditDialog(
                    beat = base,
                    onDismiss = {
                        showBeatDialog = false
                        editingBeat = null
                    },
                    onSave = { title, purpose ->
                        if (base == null) {
                            viewModel.addBeat(title, purpose)
                        } else {
                            viewModel.saveBeat(base.copy(title = title, purpose = purpose))
                        }
                        showBeatDialog = false
                        editingBeat = null
                    },
                    onDelete = base?.let { existing ->
                        {
                            viewModel.deleteBeat(existing.id)
                            showBeatDialog = false
                            editingBeat = null
                        }
                    }
                )
            }

            assigningBeat?.let { beat ->
                AssignChapterDialog(
                    beat = beat,
                    chapters = current.chapters,
                    onAssign = { chapterNumber ->
                        viewModel.saveBeat(beat.copy(chapterNumber = chapterNumber))
                        assigningBeat = null
                    },
                    onDismiss = { assigningBeat = null }
                )
            }
        }
    }
}

@Composable
private fun TemplateChoiceCard(
    template: BeatSheetTemplate,
    buttonTag: String,
    onUse: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(template.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "${template.beats.size} beats · ${template.source}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                template.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onUse,
                modifier = Modifier.fillMaxWidth().testTag(buttonTag)
            ) { Text("Use this beat sheet") }
        }
    }
}

@Composable
private fun TemplatePickerDialog(
    currentKey: String,
    onPick: (BeatSheetTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change beat sheet", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Pick a template. Your current beats are replaced after you confirm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StructureTemplates.all.forEach { template ->
                    OutlinedButton(
                        onClick = { onPick(template) },
                        modifier = Modifier.fillMaxWidth().testTag("template_${template.id}")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                template.displayName + if (template.key.equals(currentKey, ignoreCase = true)) " (current)" else "",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "${template.beats.size} beats · ${template.source}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BeatCard(
    index: Int,
    beat: Beat,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleSkip: () -> Unit,
    onAssign: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth().testTag("beat_row_$index")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${index + 1}. ${beat.title.ifBlank { "Untitled beat" }}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).testTag("beat_title_$index")
                )
                if (beat.chapterNumber != null) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("beat_chapter_chip_$index")
                    ) {
                        Text(
                            "Chapter ${beat.chapterNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (beat.isSkipped) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("beat_skipped_$index")
                    ) {
                        Text(
                            "Skipped",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Text(
                beat.purpose.ifBlank { "No purpose written yet." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                TextButton(
                    onClick = onAssign,
                    modifier = Modifier.testTag("beat_assign_$index")
                ) { Text(if (beat.chapterNumber == null) "Map to chapter" else "Change chapter") }
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("beat_edit_$index")
                ) { Text("Edit") }
                TextButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.testTag("beat_up_$index")
                ) { Text("Up") }
                TextButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.testTag("beat_down_$index")
                ) { Text("Down") }
                TextButton(
                    onClick = onToggleSkip,
                    modifier = Modifier.testTag("beat_skip_$index")
                ) { Text(if (beat.isSkipped) "Include" else "Skip") }
            }
        }
    }
}

@Composable
private fun BeatEditDialog(
    beat: Beat?,
    onDismiss: () -> Unit,
    onSave: (title: String, purpose: String) -> Unit,
    onDelete: (() -> Unit)?
) {
    var title by remember(beat?.id) { mutableStateOf(beat?.title ?: "") }
    var purpose by remember(beat?.id) { mutableStateOf(beat?.purpose ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    FormDialog(
        title = if (beat == null) "Add beat" else "Edit beat",
        onDismiss = onDismiss,
        onSave = {
            if (title.isBlank()) {
                error = "Add a beat title."
            } else {
                error = null
                onSave(title.trim(), purpose.trim())
            }
        },
        saveLabel = "Save beat",
        error = error?.let { UiError(it) },
        saveTestTag = "beat_save"
    ) {
        LabeledField(
            value = title,
            onValueChange = { title = it; error = null },
            label = "Beat title (required)",
            placeholder = "e.g. Midpoint",
            testTag = "beat_title_input"
        )
        LabeledField(
            value = purpose,
            onValueChange = { purpose = it },
            label = "Purpose in plain English",
            supporting = "Say what this beat does for the story. A chapter mapped to this beat can use this purpose in the chapter-purpose check.",
            singleLine = false,
            minLines = 3,
            testTag = "beat_purpose_input"
        )
        Text(
            "Rename freely. This beat sheet is stored with your story on this phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (onDelete != null) {
            TextButton(
                onClick = onDelete,
                modifier = Modifier.testTag("beat_delete")
            ) { Text("Remove this beat") }
        }
    }
}

@Composable
private fun AssignChapterDialog(
    beat: Beat,
    chapters: List<Chapter>,
    onAssign: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Map \"${beat.title.ifBlank { "Untitled beat" }}\" to a chapter", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Choose the chapter this beat covers. The chapter shows the beat and can use its purpose.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { onAssign(null) },
                    modifier = Modifier.fillMaxWidth().testTag("beat_chapter_none")
                ) { Text("Not mapped to a chapter") }
                chapters.sortedBy { it.number }.forEach { chapter ->
                    val label = "Chapter ${chapter.number}" +
                        if (chapter.title.isNotBlank()) ": ${chapter.title.trim()}" else ""
                    val selected = beat.chapterNumber == chapter.number
                    OutlinedButton(
                        onClick = { onAssign(chapter.number) },
                        modifier = Modifier.fillMaxWidth().testTag("beat_chapter_${chapter.number}")
                    ) { Text(label + if (selected) " (current)" else "") }
                }
                if (chapters.isEmpty()) {
                    Text(
                        "No chapters yet. Add a chapter first in the Chapters tab.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
