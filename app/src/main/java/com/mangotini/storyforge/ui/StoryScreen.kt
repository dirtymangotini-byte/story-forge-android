package com.mangotini.storyforge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mangotini.storyforge.AppContainer
import com.mangotini.storyforge.ai.AiException
import com.mangotini.storyforge.ai.AiService
import com.mangotini.storyforge.ai.AppSettings
import com.mangotini.storyforge.ai.ArcGoalProposal
import com.mangotini.storyforge.ai.TargetProposal
import com.mangotini.storyforge.ai.ActiveProviderState
import com.mangotini.storyforge.ai.activeProviderState
import com.mangotini.storyforge.core.BeatSheetOps
import com.mangotini.storyforge.core.ChapterPurposeCheck
import com.mangotini.storyforge.core.StructureTemplates
import com.mangotini.storyforge.core.TextUtils
import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.CharacterEntity
import com.mangotini.storyforge.data.ContinuityEntry
import com.mangotini.storyforge.data.PlaceEntity
import com.mangotini.storyforge.data.ScenePlan
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryDetail
import com.mangotini.storyforge.data.StoryPromise
import com.mangotini.storyforge.data.StoryRepository
import com.mangotini.storyforge.data.SubArc
import com.mangotini.storyforge.data.TryFailAttempt
import com.mangotini.storyforge.data.TryFailGoal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

class StoryViewModel(
    private val repository: StoryRepository,
    private val aiService: AiService,
    val storyId: Long
) : ViewModel() {
    val detail: StateFlow<StoryDetail?> = repository.observeStoryDetail(storyId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<UiError?>(null)
    val message: StateFlow<UiError?> = _message

    fun clearMessage() {
        _message.value = null
    }

    private fun mutate(block: suspend () -> Unit) {
        _message.value = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = UiError(e.message ?: "Could not save the change. Nothing was changed.")
            }
        }
    }

    fun saveStory(story: Story) = mutate { repository.updateStory(story) }

    fun updateSummary(text: String) = mutate { repository.updateSummary(storyId, text) }

    fun saveCharacter(item: CharacterEntity) = mutate { repository.saveCharacter(item) }

    fun deleteCharacter(id: Long) = mutate { repository.deleteCharacter(id) }

    fun savePlace(item: PlaceEntity) = mutate { repository.savePlace(item) }

    fun deletePlace(id: Long) = mutate { repository.deletePlace(id) }

    fun saveSubArc(item: SubArc) = mutate { repository.saveSubArc(item) }

    fun deleteSubArc(id: Long) = mutate { repository.deleteSubArc(id) }

    fun saveContinuity(item: ContinuityEntry) = mutate { repository.saveContinuity(item) }

    fun deleteContinuity(item: ContinuityEntry) = mutate { repository.deleteContinuity(item) }

    // ---- Beat sheet ----

    fun applyBeatTemplate(templateKey: String) = mutate { repository.applyBeatTemplate(storyId, templateKey) }

    fun addBeat(title: String, purpose: String) = mutate { repository.addBeat(storyId, title, purpose) }

    fun saveBeat(beat: Beat) = mutate { repository.saveBeat(beat) }

    fun deleteBeat(id: Long) = mutate { repository.deleteBeat(id) }

    fun moveBeat(beatId: Long, delta: Int) = mutate { repository.moveBeat(storyId, beatId, delta) }

    // ---- Scene and sequel ----

    fun saveScenePlan(plan: ScenePlan) = mutate { repository.saveScenePlan(plan) }

    fun deleteScenePlan(id: Long) = mutate { repository.deleteScenePlan(id) }

    // ---- Try-fail cycles ----

    fun saveTryFailGoal(goal: TryFailGoal) = mutate { repository.saveTryFailGoal(goal) }

    fun deleteTryFailGoal(id: Long) = mutate { repository.deleteTryFailGoal(id) }

    fun saveTryFailAttempt(attempt: TryFailAttempt) = mutate { repository.saveTryFailAttempt(attempt) }

    fun deleteTryFailAttempt(id: Long) = mutate { repository.deleteTryFailAttempt(id) }

    // ---- Promise and payoff ----

    fun savePromise(item: StoryPromise) = mutate { repository.savePromise(item) }

    fun deletePromise(item: StoryPromise) = mutate { repository.deletePromise(item) }

    fun saveTarget(chapter: Chapter) = mutate { repository.updateChapterTarget(chapter) }

    fun deleteChapter(chapterId: Long) = mutate { repository.deleteChapter(chapterId) }

    fun addChapter(onCreated: (Long) -> Unit) {
        _message.value = null
        viewModelScope.launch {
            try {
                val id = repository.addChapter(storyId)
                if (id > 0L) onCreated(id) else _message.value = UiError("Could not add a chapter. Nothing was changed.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = UiError(e.message ?: "Could not add a chapter. Nothing was changed.")
            }
        }
    }

    fun deleteStory(onDone: (Boolean) -> Unit) {
        _message.value = null
        viewModelScope.launch {
            try {
                repository.deleteStory(storyId)
                onDone(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = UiError(e.message ?: "Could not delete the story. Nothing was changed.")
                onDone(false)
            }
        }
    }

    suspend fun proposeArcGoals(): Result<ArcGoalProposal> = aiCall {
        val story = detail.value?.story
            ?: repository.storyDetailOnce(storyId)?.story
            ?: throw AiException("This story is no longer available.")
        aiService.proposeArcGoals(story)
    }

    suspend fun suggestTarget(chapter: Chapter): Result<TargetProposal> = aiCall {
        val current = detail.value ?: repository.storyDetailOnce(storyId)
            ?: throw AiException("This story is no longer available.")
        aiService.suggestTarget(
            story = current.story,
            allSubArcs = current.subArcs,
            existingChapters = current.chapters,
            chapter = chapter,
            characters = current.characters,
            places = current.places
        )
    }
}

private sealed interface StoryDialog {
    data class EditStory(val story: Story) : StoryDialog
    data class ArcGoals(val story: Story) : StoryDialog
    data class EditCharacter(val item: CharacterEntity?) : StoryDialog
    data class EditPlace(val item: PlaceEntity?) : StoryDialog
    data class EditSubArc(val item: SubArc?) : StoryDialog
    data class EditContinuity(val item: ContinuityEntry?) : StoryDialog
    data class EditTarget(val chapter: Chapter) : StoryDialog
    data class DeleteStory(val story: Story) : StoryDialog
    data class DeleteCharacter(val item: CharacterEntity) : StoryDialog
    data class DeletePlace(val item: PlaceEntity) : StoryDialog
    data class DeleteSubArc(val item: SubArc) : StoryDialog
    data class DeleteContinuity(val item: ContinuityEntry) : StoryDialog
    data class DeleteChapter(val chapter: Chapter) : StoryDialog
}

@Composable
fun StoryScreen(
    container: AppContainer,
    storyId: Long,
    initialTab: StoryTab,
    settings: AppSettings,
    onBack: () -> Unit,
    onSelectTab: (StoryTab) -> Unit,
    onOpenChapter: (Long, Long) -> Unit,
    onOpenBeatSheet: () -> Unit,
    onOpenContinuityCheck: () -> Unit,
    onOpenSceneSequel: () -> Unit,
    onOpenTryFail: () -> Unit,
    onOpenPromises: () -> Unit,
    onOpenSettings: () -> Unit,
    onStoryDeleted: () -> Unit
) {
    val viewModel: StoryViewModel = viewModel(
        key = "story-$storyId",
        factory = viewModelFactory {
            initializer { StoryViewModel(container.storyRepository, container.aiService, storyId) }
        }
    )
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<StoryDialog?>(null) }
    var deletingStory by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = detail?.story?.title ?: "Story",
                subtitle = detail?.let { "${it.chapters.size} chapters · ${it.chapters.count { c -> c.isFinished }} finished" },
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
                Text("Loading story…", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                TabRow(
                    selectedTabIndex = StoryTab.entries.indexOf(initialTab),
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    StoryTab.entries.forEach { tab ->
                        Tab(
                            selected = initialTab == tab,
                            onClick = { onSelectTab(tab) },
                            text = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                        )
                    }
                }
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActiveProviderBanner(settings = settings, onClick = onOpenSettings)
                    if (message != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NoticeCard(
                                message!!.message,
                                NoticeTone.ERROR,
                                Modifier.weight(1f).testTag("story_error")
                            )
                            TextButton(onClick = { viewModel.clearMessage() }) { Text("Dismiss") }
                        }
                    }
                }
                when (initialTab) {
                    StoryTab.OVERVIEW -> OverviewTab(
                        detail = current,
                        onEditStory = { dialog = StoryDialog.EditStory(current.story) },
                        onEditArc = { dialog = StoryDialog.ArcGoals(current.story) },
                        onSaveSummary = { viewModel.updateSummary(it) },
                        onOpenBeatSheet = onOpenBeatSheet,
                        onOpenContinuityCheck = onOpenContinuityCheck,
                        onOpenSceneSequel = onOpenSceneSequel,
                        onOpenTryFail = onOpenTryFail,
                        onOpenPromises = onOpenPromises,
                        onDeleteStory = { dialog = StoryDialog.DeleteStory(current.story) }
                    )
                    StoryTab.BIBLE -> BibleTab(
                        detail = current,
                        onAddCharacter = { dialog = StoryDialog.EditCharacter(null) },
                        onEditCharacter = { dialog = StoryDialog.EditCharacter(it) },
                        onDeleteCharacter = { dialog = StoryDialog.DeleteCharacter(it) },
                        onAddPlace = { dialog = StoryDialog.EditPlace(null) },
                        onEditPlace = { dialog = StoryDialog.EditPlace(it) },
                        onDeletePlace = { dialog = StoryDialog.DeletePlace(it) },
                        onAddContinuity = { dialog = StoryDialog.EditContinuity(null) },
                        onEditContinuity = { dialog = StoryDialog.EditContinuity(it) },
                        onDeleteContinuity = { dialog = StoryDialog.DeleteContinuity(it) }
                    )
                    StoryTab.ARCS -> ArcsTab(
                        detail = current,
                        onEditArc = { dialog = StoryDialog.ArcGoals(current.story) },
                        onAddSubArc = { dialog = StoryDialog.EditSubArc(null) },
                        onEditSubArc = { dialog = StoryDialog.EditSubArc(it) },
                        onDeleteSubArc = { dialog = StoryDialog.DeleteSubArc(it) }
                    )
                    StoryTab.CHAPTERS -> ChaptersTab(
                        detail = current,
                        onOpenChapter = { onOpenChapter(storyId, it) },
                        onAddChapter = {
                            viewModel.addChapter { newId ->
                                if (newId > 0L) onOpenChapter(storyId, newId)
                            }
                        },
                        onEditTarget = { dialog = StoryDialog.EditTarget(it) },
                        onDeleteChapter = { dialog = StoryDialog.DeleteChapter(it) }
                    )
                }
            }
        }
    }

    val providerState = settings.activeProviderState()
    val providerReady = providerState is ActiveProviderState.Ready
    val providerName = (providerState as? ActiveProviderState.Ready)?.let { "${it.type.label} · ${it.model}" } ?: ""
    val currentDetail = detail
    when (val active = dialog) {
        null -> Unit
        is StoryDialog.EditStory -> StoryMetaDialog(
            story = active.story,
            onDismiss = { dialog = null },
            onSave = { viewModel.saveStory(it); dialog = null }
        )
        is StoryDialog.ArcGoals -> ArcGoalsDialog(
            story = active.story,
            providerReady = providerReady,
            providerName = providerName,
            onDismiss = { dialog = null },
            onSave = { viewModel.saveStory(it); dialog = null },
            onSuggest = { viewModel.proposeArcGoals() }
        )
        is StoryDialog.EditCharacter -> CharacterDialog(
            item = active.item,
            storyId = storyId,
            onDismiss = { dialog = null },
            onSave = { viewModel.saveCharacter(it); dialog = null }
        )
        is StoryDialog.EditPlace -> PlaceDialog(
            item = active.item,
            storyId = storyId,
            onDismiss = { dialog = null },
            onSave = { viewModel.savePlace(it); dialog = null }
        )
        is StoryDialog.EditSubArc -> SubArcDialog(
            item = active.item,
            storyId = storyId,
            chapterCount = currentDetail?.chapters?.size ?: 0,
            onDismiss = { dialog = null },
            onSave = { viewModel.saveSubArc(it); dialog = null }
        )
        is StoryDialog.EditContinuity -> ContinuityDialog(
            item = active.item,
            storyId = storyId,
            onDismiss = { dialog = null },
            onSave = { viewModel.saveContinuity(it); dialog = null }
        )
        is StoryDialog.EditTarget -> TargetEditorDialog(
            chapter = active.chapter,
            subArcs = currentDetail?.subArcs.orEmpty(),
            defaultWords = currentDetail?.story?.wordsPerChapter ?: 2500,
            beats = currentDetail?.beats.orEmpty(),
            onDismiss = { dialog = null },
            onSave = {
                viewModel.saveTarget(it)
                dialog = null
            },
            onSuggest = { viewModel.suggestTarget(it) }
        )
        is StoryDialog.DeleteStory -> ConfirmDialog(
            title = "Delete story?",
            message = "Delete \"${active.story.title}\" with its chapters, drafts, versions, bible, and continuity notes? This cannot be undone.",
            confirmLabel = "Delete story",
            onConfirm = {
                if (!deletingStory) {
                    deletingStory = true
                    viewModel.deleteStory { ok ->
                        deletingStory = false
                        if (ok) {
                            dialog = null
                            onStoryDeleted()
                        }
                    }
                }
            },
            onDismiss = { if (!deletingStory) dialog = null },
            destructive = true,
            busy = deletingStory,
            confirmTestTag = "confirm_delete_story"
        )
        is StoryDialog.DeleteCharacter -> ConfirmDialog(
            title = "Delete character?",
            message = "Remove \"${active.item.name}\" from the story bible? Existing chapter text is not changed.",
            confirmLabel = "Delete",
            onConfirm = { viewModel.deleteCharacter(active.item.id); dialog = null },
            onDismiss = { dialog = null },
            destructive = true
        )
        is StoryDialog.DeletePlace -> ConfirmDialog(
            title = "Delete place?",
            message = "Remove \"${active.item.name}\" from the story bible? Existing chapter text is not changed.",
            confirmLabel = "Delete",
            onConfirm = { viewModel.deletePlace(active.item.id); dialog = null },
            onDismiss = { dialog = null },
            destructive = true
        )
        is StoryDialog.DeleteSubArc -> ConfirmDialog(
            title = "Delete sub-arc?",
            message = "Remove \"${active.item.title}\" from this story? Chapters keep their text; it will be unticked from chapter targets.",
            confirmLabel = "Delete",
            onConfirm = { viewModel.deleteSubArc(active.item.id); dialog = null },
            onDismiss = { dialog = null },
            destructive = true
        )
        is StoryDialog.DeleteContinuity -> ConfirmDialog(
            title = "Delete continuity note?",
            message = "Remove this note from future AI context? Existing chapter text is not changed.",
            confirmLabel = "Delete",
            onConfirm = { viewModel.deleteContinuity(active.item); dialog = null },
            onDismiss = { dialog = null },
            destructive = true
        )
        is StoryDialog.DeleteChapter -> ConfirmDialog(
            title = "Delete chapter?",
            message = "Delete Chapter ${active.chapter.number} with its draft and every saved version? This cannot be undone. Later chapters will be renumbered.",
            confirmLabel = "Delete chapter",
            onConfirm = { viewModel.deleteChapter(active.chapter.id); dialog = null },
            onDismiss = { dialog = null },
            destructive = true
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun OverviewTab(
    detail: StoryDetail,
    onEditStory: () -> Unit,
    onEditArc: () -> Unit,
    onSaveSummary: (String) -> Unit,
    onOpenBeatSheet: () -> Unit,
    onOpenContinuityCheck: () -> Unit,
    onOpenSceneSequel: () -> Unit,
    onOpenTryFail: () -> Unit,
    onOpenPromises: () -> Unit,
    onDeleteStory: () -> Unit
) {
    val story = detail.story
    var editingSummary by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("overview_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "Story details",
                action = { TextButton(onClick = onEditStory, modifier = Modifier.testTag("overview_edit_details")) { Text("Edit") } }
            ) {
                InfoLine("Premise", story.premise.trim().ifBlank { "Not set. Edit details to add one so the AI has a premise to work from." })
                InfoLine("Genre / Tone", listOf(story.genre.trim(), story.tone.trim()).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Not set" })
                InfoLine("Audience", story.audience.trim().ifBlank { "Not set" })
                InfoLine("Point of view / Tense", "${story.pov.ifBlank { "Not set" }} · ${story.tense.ifBlank { "Not set" }}")
                InfoLine("Structure", story.structure.ifBlank { "Not set" })
                InfoLine("Setting", story.setting.trim().ifBlank { "Not set" })
                InfoLine(
                    "Length goal",
                    "${story.targetChapters} chapters · about ${String.format(Locale.getDefault(), "%,d", story.wordsPerChapter)} words each"
                )
            }
        }
        item {
            SectionCard(
                title = "Overarching arc",
                action = { TextButton(onClick = onEditArc, modifier = Modifier.testTag("overview_edit_arc")) { Text("Edit / Suggest") } }
            ) {
                InfoLine("Story question", story.arcQuestion.trim().ifBlank { "Not set" })
                InfoLine("Protagonist want", story.arcWant.trim().ifBlank { "Not set" })
                InfoLine("Protagonist need", story.arcNeed.trim().ifBlank { "Not set" })
                InfoLine("Theme", story.arcTheme.trim().ifBlank { "Not set" })
                InfoLine("Promised ending feeling", story.arcPromisedFeeling.trim().ifBlank { "Not set" })
                InfoLine("Must be true at the end", story.arcMustBeTrue.trim().ifBlank { "Not set" })
                Text(
                    "These stay in every chapter prompt. You can write them yourself or ask the AI for a proposal to review.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            SectionCard(
                title = "Story so far",
                action = { TextButton(onClick = { editingSummary = true }, modifier = Modifier.testTag("overview_edit_summary")) { Text("Edit") } }
            ) {
                Text(
                    story.summary.trim().ifBlank { "No summary yet. Finish a chapter to update it with AI, or write it by hand." },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "This rolling summary is sent with every chapter prompt. Finish chapter with AI updates it; the AI is told to use only facts already in the summary and the chapter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            SectionCard(title = "Story craft") {
                val template = StructureTemplates.byKey(story.structure)
                val activeBeats = detail.beats.filter { !it.isSkipped }
                InfoLine(
                    "Beat sheet",
                    (template?.displayName ?: story.structure.ifBlank { "Not chosen" }) +
                        " · ${detail.beats.size} beats · ${activeBeats.count { it.chapterNumber != null }} mapped to chapters"
                )
                FilledTonalButton(
                    onClick = onOpenBeatSheet,
                    modifier = Modifier.fillMaxWidth().testTag("open_beat_sheet")
                ) { Text("Open beat sheet") }
                FilledTonalButton(
                    onClick = onOpenContinuityCheck,
                    modifier = Modifier.fillMaxWidth().testTag("open_continuity_check")
                ) { Text("Run continuity check") }
                InfoLine(
                    "Scene & sequel plans",
                    "${detail.scenePlans.size} plan(s)"
                )
                FilledTonalButton(
                    onClick = onOpenSceneSequel,
                    modifier = Modifier.fillMaxWidth().testTag("open_scene_sequel")
                ) { Text("Plan scene & sequel") }
                InfoLine(
                    "Try-fail cycles",
                    "${detail.tryFailGoals.size} goal(s) · ${detail.tryFailAttempts.size} tries"
                )
                FilledTonalButton(
                    onClick = onOpenTryFail,
                    modifier = Modifier.fillMaxWidth().testTag("open_try_fail")
                ) { Text("Track try-fail cycles") }
                InfoLine(
                    "Promise & payoff",
                    "${detail.promises.size} registered · ${detail.promises.count { it.payoffChapterId == null }} not tied to a payoff chapter"
                )
                FilledTonalButton(
                    onClick = onOpenPromises,
                    modifier = Modifier.fillMaxWidth().testTag("open_promises")
                ) { Text("Open promise & payoff register") }
                Text(
                    "Each beat has a plain-English purpose. Map a beat to a chapter to use its purpose in the " +
                        "chapter-purpose check. The continuity check lists open threads, untied chapter purposes, and " +
                        "unpaid promises from your own text only. Scene and sequel plans, try-fail cycles, and the " +
                        "promise register go into the chapter AI prompt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            SectionCard(title = "Progress") {
                InfoLine("Chapters", "${detail.chapters.size} chapter targets · ${detail.chapters.count { it.isFinished }} finished")
                InfoLine(
                    "Story bible",
                    "${detail.characters.size} characters · ${detail.places.size} places · ${detail.subArcs.size} sub-arcs · ${detail.continuity.size} continuity notes"
                )
            }
        }
        item {
            TextButton(
                onClick = onDeleteStory,
                modifier = Modifier.testTag("overview_delete_story")
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Delete this story")
            }
        }
    }

    if (editingSummary) {
        SummaryDialog(
            initial = story.summary,
            onDismiss = { editingSummary = false },
            onSave = {
                onSaveSummary(it)
                editingSummary = false
            }
        )
    }
}

@Composable
private fun SummaryDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    FormDialog(
        title = "Story so far",
        onDismiss = onDismiss,
        onSave = { onSave(text.trim()) },
        saveLabel = "Save summary",
        saveTestTag = "summary_save"
    ) {
        LabeledField(
            value = text,
            onValueChange = { text = it },
            label = "Rolling story summary",
            supporting = "Kept in every chapter prompt. Leave blank to start with no summary.",
            singleLine = false,
            minLines = 8,
            testTag = "summary_text"
        )
        Text(
            "This is your editable summary. Finishing a chapter with AI proposes an updated summary only from the previous summary and that chapter.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BibleTab(
    detail: StoryDetail,
    onAddCharacter: () -> Unit,
    onEditCharacter: (CharacterEntity) -> Unit,
    onDeleteCharacter: (CharacterEntity) -> Unit,
    onAddPlace: () -> Unit,
    onEditPlace: (PlaceEntity) -> Unit,
    onDeletePlace: (PlaceEntity) -> Unit,
    onAddContinuity: () -> Unit,
    onEditContinuity: (ContinuityEntry) -> Unit,
    onDeleteContinuity: (ContinuityEntry) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("bible_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "Characters",
                action = {
                    TextButton(onClick = onAddCharacter, modifier = Modifier.testTag("add_character")) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Add")
                    }
                }
            ) {
                if (detail.characters.isEmpty()) {
                    Text(
                        "No characters yet. Add the people who matter; only characters named in a chapter target (or marked always include) go into its prompt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    detail.characters.forEachIndexed { index, character ->
                        if (index > 0) Text("· · ·", color = MaterialTheme.colorScheme.outlineVariant)
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Filled.Person,
                                contentDescription = null,
                                modifier = Modifier.padding(top = 2.dp).size(18.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    character.name + if (character.role.isNotBlank()) " — ${character.role}" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (character.alwaysInclude) {
                                    Text("Always included in chapter context", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                if (character.description.isNotBlank()) Text(character.description, style = MaterialTheme.typography.bodySmall)
                                if (character.want.isNotBlank()) Text("Wants: ${character.want}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (character.need.isNotBlank()) Text("Needs: ${character.need}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (character.secret.isNotBlank()) Text("Secret: ${character.secret}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(
                                onClick = { onEditCharacter(character) },
                                modifier = Modifier.size(36.dp).testTag("edit_character_${character.id}")
                            ) { Icon(Icons.Filled.Edit, contentDescription = "Edit character", modifier = Modifier.size(18.dp)) }
                            IconButton(
                                onClick = { onDeleteCharacter(character) },
                                modifier = Modifier.size(36.dp).testTag("delete_character_${character.id}")
                            ) { Icon(Icons.Filled.Delete, contentDescription = "Delete character", modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
        }
        item {
            SectionCard(
                title = "Places",
                action = {
                    TextButton(onClick = onAddPlace, modifier = Modifier.testTag("add_place")) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Add")
                    }
                }
            ) {
                if (detail.places.isEmpty()) {
                    Text(
                        "No places yet. Add locations you want the AI to keep consistent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    detail.places.forEachIndexed { index, place ->
                        if (index > 0) Text("· · ·", color = MaterialTheme.colorScheme.outlineVariant)
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Filled.Place,
                                contentDescription = null,
                                modifier = Modifier.padding(top = 2.dp).size(18.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(place.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (place.alwaysInclude) {
                                    Text("Always included in chapter context", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                if (place.description.isNotBlank()) Text(place.description, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(
                                onClick = { onEditPlace(place) },
                                modifier = Modifier.size(36.dp).testTag("edit_place_${place.id}")
                            ) { Icon(Icons.Filled.Edit, contentDescription = "Edit place", modifier = Modifier.size(18.dp)) }
                            IconButton(
                                onClick = { onDeletePlace(place) },
                                modifier = Modifier.size(36.dp).testTag("delete_place_${place.id}")
                            ) { Icon(Icons.Filled.Delete, contentDescription = "Delete place", modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
        }
        item {
            SectionCard(
                title = "Continuity list",
                action = {
                    TextButton(onClick = onAddContinuity, modifier = Modifier.testTag("add_continuity")) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Add")
                    }
                }
            ) {
                Text(
                    "Facts, names, objects, and promises that must stay consistent. Add them by hand; P1 does not update this list automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (detail.continuity.isEmpty()) {
                    Text("No continuity notes yet.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    detail.continuity.forEach { entry ->
                        Row(verticalAlignment = Alignment.Top) {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ) {
                                Text(
                                    entry.kind.ifBlank { "Fact" },
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(entry.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = { onEditContinuity(entry) },
                                modifier = Modifier.size(34.dp).testTag("edit_continuity_${entry.id}")
                            ) { Icon(Icons.Filled.Edit, contentDescription = "Edit continuity note", modifier = Modifier.size(17.dp)) }
                            IconButton(
                                onClick = { onDeleteContinuity(entry) },
                                modifier = Modifier.size(34.dp).testTag("delete_continuity_${entry.id}")
                            ) { Icon(Icons.Filled.Delete, contentDescription = "Delete continuity note", modifier = Modifier.size(17.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArcsTab(
    detail: StoryDetail,
    onEditArc: () -> Unit,
    onAddSubArc: () -> Unit,
    onEditSubArc: (SubArc) -> Unit,
    onDeleteSubArc: (SubArc) -> Unit
) {
    val story = detail.story
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "Overarching arc goals",
                action = { TextButton(onClick = onEditArc, modifier = Modifier.testTag("arcs_edit_arc")) { Text("Edit / Suggest") } }
            ) {
                InfoLine("Story question", story.arcQuestion.trim().ifBlank { "Not set" })
                InfoLine("Protagonist want", story.arcWant.trim().ifBlank { "Not set" })
                InfoLine("Protagonist need", story.arcNeed.trim().ifBlank { "Not set" })
                InfoLine("Theme", story.arcTheme.trim().ifBlank { "Not set" })
                InfoLine("Promised ending feeling", story.arcPromisedFeeling.trim().ifBlank { "Not set" })
                InfoLine("Must be true at the end", story.arcMustBeTrue.trim().ifBlank { "Not set" })
                Text(
                    "Arc goals are never trimmed from a chapter prompt. The AI may propose them from your premise and write UNKNOWN for anything it cannot tell.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sub-arcs", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = onAddSubArc, modifier = Modifier.testTag("add_subarc")) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add sub-arc")
                }
            }
        }
        if (detail.subArcs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.Flag,
                    title = "No sub-arcs yet",
                    body = "Add a plot thread, character arc, relationship, or mystery. Link it to chapters from each chapter target."
                )
            }
        } else {
            items(detail.subArcs, key = { it.id }) { arc ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("subarc_card_${arc.id}")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(arc.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    arc.kind.ifBlank { "Sub-arc" } + plannedRange(arc),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = { onEditSubArc(arc) },
                                modifier = Modifier.size(36.dp).testTag("edit_subarc_${arc.id}")
                            ) { Icon(Icons.Filled.Edit, contentDescription = "Edit sub-arc", modifier = Modifier.size(18.dp)) }
                            IconButton(
                                onClick = { onDeleteSubArc(arc) },
                                modifier = Modifier.size(36.dp).testTag("delete_subarc_${arc.id}")
                            ) { Icon(Icons.Filled.Delete, contentDescription = "Delete sub-arc", modifier = Modifier.size(18.dp)) }
                        }
                        if (arc.want.isNotBlank()) InfoLine("Wants", arc.want)
                        if (arc.obstacle.isNotBlank()) InfoLine("Obstacle", arc.obstacle)
                        if (arc.startState.isNotBlank()) InfoLine("Starts", arc.startState)
                        if (arc.targetEndState.isNotBlank()) InfoLine("Target end", arc.targetEndState)
                        if (arc.want.isBlank() && arc.obstacle.isBlank() && arc.startState.isBlank() && arc.targetEndState.isBlank()) {
                            Text(
                                "No details yet. Edit this sub-arc to add what it wants, what blocks it, and how it should end.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun plannedRange(arc: SubArc): String = when {
    arc.startChapter != null && arc.endChapter != null -> " · planned chapters ${arc.startChapter}–${arc.endChapter}"
    arc.startChapter != null -> " · starts planned for chapter ${arc.startChapter}"
    arc.endChapter != null -> " · ends planned for chapter ${arc.endChapter}"
    else -> " · no planned chapter range"
}

@Composable
private fun ChaptersTab(
    detail: StoryDetail,
    onOpenChapter: (Long) -> Unit,
    onAddChapter: () -> Unit,
    onEditTarget: (Chapter) -> Unit,
    onDeleteChapter: (Chapter) -> Unit
) {
    val story = detail.story
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("chapters_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${detail.chapters.size} chapter targets · ${detail.chapters.count { it.isFinished }} finished",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(onClick = onAddChapter, modifier = Modifier.testTag("add_chapter")) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add chapter")
                }
            }
        }
        if (detail.chapters.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.MenuBook,
                    title = "No chapters yet",
                    body = "Add Chapter 1 to start. Each chapter needs a purpose before AI generation unlocks.",
                    actionLabel = "Add chapter",
                    onAction = onAddChapter,
                    actionTestTag = "add_first_chapter"
                )
            }
        } else {
            items(detail.chapters, key = { it.id }) { chapter ->
                val targetWords = if (chapter.targetWords > 0) chapter.targetWords else story.wordsPerChapter
                val arcTitles = detail.subArcs.filter { it.id in TextUtils.parseIds(chapter.subArcIds) }
                    .map { it.title.trim().ifBlank { "Untitled sub-arc" } }
                val purposeStatus = ChapterPurposeCheck.evaluate(chapter, detail.beats)
                val mappedBeats = BeatSheetOps.mappedToChapter(detail.beats, chapter.number)
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("chapter_row_${chapter.number}")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Chapter ${chapter.number}" + if (chapter.title.isNotBlank()) ": ${chapter.title.trim()}" else "",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (chapter.isFinished) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ) {
                                    Text(
                                        "FINISHED",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            listOfNotNull(
                                chapter.pov.trim().takeIf { it.isNotBlank() }?.let { "POV: $it" },
                                chapter.place.trim().takeIf { it.isNotBlank() }?.let { "Place: $it" },
                                "$targetWords target words"
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!purposeStatus.ready) {
                            Text(
                                "No purpose yet. Generation is blocked until this chapter has a purpose, or a beat with a purpose is mapped to it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                if (purposeStatus.fromBeat) {
                                    "Purpose (from beat \"${purposeStatus.beatTitle}\"): ${purposeStatus.effectivePurpose}"
                                } else {
                                    purposeStatus.effectivePurpose
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (mappedBeats.isNotEmpty()) {
                            Text(
                                "Beat: " + mappedBeats.joinToString("; ") { beat ->
                                    beat.title.trim().ifBlank { "Untitled beat" } + if (beat.isSkipped) " (skipped)" else ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.testTag("chapter_beat_${chapter.number}")
                            )
                        }
                        if (chapter.beats.isNotBlank()) {
                            Text(
                                "Beats: " + chapter.beats.trim().replace('\n', ' '),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (arcTitles.isNotEmpty()) {
                            Text(
                                "Sub-arcs: ${arcTitles.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { onEditTarget(chapter) },
                                modifier = Modifier.testTag("edit_target_${chapter.number}")
                            ) { Text("Edit target") }
                            TextButton(
                                onClick = { onDeleteChapter(chapter) },
                                modifier = Modifier.testTag("delete_chapter_${chapter.number}")
                            ) { Text("Delete") }
                            Spacer(Modifier.width(4.dp))
                            Button(
                                onClick = { onOpenChapter(chapter.id) },
                                modifier = Modifier.testTag("open_chapter_${chapter.number}")
                            ) { Text("Open") }
                        }
                    }
                }
            }
        }
    }
}
