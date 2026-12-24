package com.mangotini.storyforge.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mangotini.storyforge.AppContainer
import com.mangotini.storyforge.ai.AiException
import com.mangotini.storyforge.ai.AiService
import com.mangotini.storyforge.ai.AppSettings
import com.mangotini.storyforge.ai.StreamChunk
import com.mangotini.storyforge.ai.TargetProposal
import com.mangotini.storyforge.ai.activeProviderState
import com.mangotini.storyforge.ai.ActiveProviderState
import com.mangotini.storyforge.core.BeatSheetOps
import com.mangotini.storyforge.core.ChapterAction
import com.mangotini.storyforge.core.ChapterPackRequest
import com.mangotini.storyforge.core.ChapterPurposeCheck
import com.mangotini.storyforge.core.ContextBuilder
import com.mangotini.storyforge.core.MarkdownExporter
import com.mangotini.storyforge.core.PackOutcome
import com.mangotini.storyforge.core.TextUtils
import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.ChapterVersion
import com.mangotini.storyforge.data.CharacterEntity
import com.mangotini.storyforge.data.ContinuityEntry
import com.mangotini.storyforge.data.PlaceEntity
import com.mangotini.storyforge.data.ScenePlan
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryPromise
import com.mangotini.storyforge.data.StoryRepository
import com.mangotini.storyforge.data.SubArc
import com.mangotini.storyforge.data.TryFailAttempt
import com.mangotini.storyforge.data.TryFailGoal
import com.mangotini.storyforge.data.VersionKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChapterUiState(
    val loading: Boolean = true,
    val fatalError: String? = null,
    val story: Story? = null,
    val chapter: Chapter? = null,
    val allChapters: List<Chapter> = emptyList(),
    val subArcs: List<SubArc> = emptyList(),
    val characters: List<CharacterEntity> = emptyList(),
    val places: List<PlaceEntity> = emptyList(),
    val continuity: List<ContinuityEntry> = emptyList(),
    val beats: List<Beat> = emptyList(),
    val scenePlans: List<ScenePlan> = emptyList(),
    val tryFailGoals: List<TryFailGoal> = emptyList(),
    val tryFailAttempts: List<TryFailAttempt> = emptyList(),
    val promises: List<StoryPromise> = emptyList(),
    val editorValue: TextFieldValue = TextFieldValue(""),
    val versions: List<ChapterVersion> = emptyList(),
    val isGenerating: Boolean = false,
    val generatingLabel: String? = null,
    val streamPreview: String? = null,
    val error: UiError? = null,
    val info: String? = null,
    val isSavingVersion: Boolean = false,
    val finishBusy: Boolean = false,
    val finishError: UiError? = null
)

class ChapterViewModel(
    private val repository: StoryRepository,
    private val aiService: AiService,
    private val storyId: Long,
    private val chapterId: Long
) : ViewModel() {
    private val _state = MutableStateFlow(ChapterUiState())
    val state: StateFlow<ChapterUiState> = _state

    private var initialized = false
    private var lastSavedDraft: String? = null
    private var dirty = false
    private var autosaveJob: Job? = null
    private var generationJob: Job? = null
    private var stopSignal: CompletableDeferred<Unit>? = null
    private var stoppedByUser = false

    init {
        viewModelScope.launch {
            combine(
                repository.observeStoryDetail(storyId),
                repository.observeDraft(chapterId),
                repository.observeVersions(chapterId)
            ) { detail, draft, versions ->
                Triple(detail, draft, versions)
            }.collect { (detail, draft, versions) ->
                val story = detail?.story
                val chapter = detail?.chapters?.firstOrNull { it.id == chapterId }
                if (story == null || chapter == null) {
                    _state.update {
                        it.copy(
                            loading = false,
                            fatalError = "This chapter is no longer available. It may have been deleted."
                        )
                    }
                    return@collect
                }
                val incoming = draft?.text ?: ""
                val current = _state.value
                val editorValue = when {
                    !initialized -> {
                        initialized = true
                        lastSavedDraft = incoming
                        dirty = false
                        TextFieldValue(incoming, selection = TextRange(incoming.length))
                    }
                    current.isGenerating -> current.editorValue
                    !dirty && current.editorValue.text != incoming -> {
                        lastSavedDraft = incoming
                        TextFieldValue(incoming, selection = TextRange(incoming.length))
                    }
                    else -> current.editorValue
                }
                _state.update { previous ->
                    previous.copy(
                        loading = false,
                        fatalError = null,
                        story = story,
                        chapter = chapter,
                        allChapters = detail.chapters,
                        subArcs = detail.subArcs,
                        characters = detail.characters,
                        places = detail.places,
                        continuity = detail.continuity,
                        beats = detail.beats,
                        scenePlans = detail.scenePlans,
                        tryFailGoals = detail.tryFailGoals,
                        tryFailAttempts = detail.tryFailAttempts,
                        promises = detail.promises,
                        versions = versions,
                        editorValue = editorValue
                    )
                }
            }
        }
    }

    fun onEditorValueChange(value: TextFieldValue) {
        val previous = _state.value
        if (previous.isGenerating) return
        val textChanged = value.text != previous.editorValue.text
        _state.update {
            it.copy(
                editorValue = value,
                error = if (textChanged) null else it.error,
                info = if (textChanged) null else it.info
            )
        }
        if (textChanged) {
            dirty = value.text != lastSavedDraft
            if (dirty) {
                scheduleAutosave(value.text)
            } else {
                autosaveJob?.cancel()
                autosaveJob = null
            }
        }
    }

    private fun scheduleAutosave(text: String) {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(800)
            if (dirty && _state.value.editorValue.text == text && !_state.value.isGenerating) {
                try {
                    repository.saveDraft(chapterId, text)
                    lastSavedDraft = text
                    if (_state.value.editorValue.text == text) dirty = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update {
                        it.copy(error = UiError("Autosave failed: ${e.message ?: "storage error"}. Your text is still on screen."))
                    }
                }
            }
        }
    }

    private suspend fun saveDraftNowSilently(text: String) {
        if (text == lastSavedDraft) {
            dirty = false
            return
        }
        repository.saveDraft(chapterId, text)
        lastSavedDraft = text
        if (_state.value.editorValue.text == text) dirty = false
    }

    suspend fun prepareToLeave(): Boolean {
        val job = generationJob
        if (_state.value.isGenerating) {
            stopGeneration()
            job?.join()
        } else if (job?.isActive == true) {
            job.cancel()
            job.join()
        }
        autosaveJob?.cancel()
        autosaveJob = null
        val snapshot = _state.value
        if (snapshot.loading || snapshot.fatalError != null || snapshot.chapter == null) return true
        return try {
            saveDraftNowSilently(snapshot.editorValue.text)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(error = UiError("Could not save the draft before leaving: ${e.message ?: "storage error"}. Your text is still on screen."))
            }
            false
        }
    }

    fun flushForBackground() {
        viewModelScope.launch {
            val snapshot = _state.value
            if (snapshot.isGenerating || snapshot.chapter == null || snapshot.loading) return@launch
            if (snapshot.editorValue.text == lastSavedDraft) return@launch
            try {
                saveDraftNowSilently(snapshot.editorValue.text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(error = UiError("Autosave failed: ${e.message ?: "storage error"}. Your text is still on screen."))
                }
            }
        }
    }

    fun updateTarget(updated: Chapter) {
        viewModelScope.launch {
            try {
                repository.updateChapterTarget(updated)
                _state.update { it.copy(error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(error = UiError("Could not save the chapter target: ${e.message ?: "storage error"}"))
                }
            }
        }
    }

    suspend fun suggestTarget(candidate: Chapter): Result<TargetProposal> = aiCall {
        val snapshot = _state.value
        val story = snapshot.story ?: throw AiException("This chapter is no longer available.")
        aiService.suggestTarget(
            story = story,
            allSubArcs = snapshot.subArcs,
            existingChapters = snapshot.allChapters,
            chapter = candidate,
            characters = snapshot.characters,
            places = snapshot.places
        )
    }

    fun saveManualVersion() {
        val snapshot = _state.value
        if (snapshot.isGenerating || snapshot.isSavingVersion) return
        val text = snapshot.editorValue.text
        if (text.isBlank()) {
            _state.update { it.copy(error = UiError("Write something before saving a version.")) }
            return
        }
        _state.update { it.copy(isSavingVersion = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                autosaveJob?.cancel()
                autosaveJob = null
                val version = repository.saveVersion(chapterId, text, VersionKind.EDITED, "")
                val currentText = _state.value.editorValue.text
                lastSavedDraft = text
                dirty = currentText != text
                if (dirty) scheduleAutosave(currentText)
                _state.update {
                    it.copy(
                        isSavingVersion = false,
                        info = "Saved as version ${version.number}.",
                        error = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isSavingVersion = false,
                        error = UiError("Could not save the version: ${e.message ?: "storage error"}")
                    )
                }
            }
        }
    }

    fun restoreVersion(versionId: Long) {
        val snapshot = _state.value
        if (snapshot.isGenerating || snapshot.isSavingVersion) return
        val target = snapshot.versions.firstOrNull { it.id == versionId } ?: return
        _state.update { it.copy(isSavingVersion = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                autosaveJob?.cancel()
                autosaveJob = null
                val currentText = _state.value.editorValue.text
                val latestText = repository.latestVersionForChapter(chapterId)?.text
                if (currentText.isNotBlank() && currentText != latestText) {
                    repository.saveVersion(
                        chapterId,
                        currentText,
                        VersionKind.EDITED,
                        "Saved automatically before restoring version ${target.number}."
                    )
                }
                val restored = repository.restoreVersion(chapterId, versionId)
                if (restored == null) {
                    _state.update {
                        it.copy(
                            isSavingVersion = false,
                            error = UiError("That version could not be restored.")
                        )
                    }
                } else {
                    lastSavedDraft = restored.text
                    dirty = false
                    _state.update {
                        it.copy(
                            isSavingVersion = false,
                            editorValue = TextFieldValue(restored.text, selection = TextRange(restored.text.length)),
                            info = "Restored version ${target.number} as new version ${restored.number}. Older versions are still here.",
                            error = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isSavingVersion = false,
                        error = UiError("Could not restore that version: ${e.message ?: "storage error"}")
                    )
                }
            }
        }
    }

    fun finishWithAi(onSuccess: () -> Unit) {
        val snapshot = _state.value
        if (snapshot.finishBusy || snapshot.isGenerating) return
        val story = snapshot.story ?: return
        val chapter = snapshot.chapter ?: return
        val text = snapshot.editorValue.text
        if (text.isBlank()) {
            _state.update { it.copy(finishError = UiError("Write chapter text before finishing.")) }
            return
        }
        _state.update { it.copy(finishBusy = true, finishError = null) }
        viewModelScope.launch {
            try {
                autosaveJob?.cancel()
                autosaveJob = null
                saveDraftNowSilently(text)
                val summary = aiService.updateSummary(story, chapter, text)
                repository.finishChapterWithSummary(chapterId, storyId, summary)
                lastSavedDraft = text
                dirty = false
                _state.update {
                    it.copy(
                        finishBusy = false,
                        finishError = null,
                        error = null,
                        info = "Chapter finished. Story so far was updated with the AI summary."
                    )
                }
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(finishBusy = false, finishError = e.toUiError()) }
            }
        }
    }

    fun finishWithoutSummary(onSuccess: () -> Unit) {
        if (_state.value.finishBusy) return
        _state.update { it.copy(finishBusy = true, finishError = null) }
        viewModelScope.launch {
            try {
                autosaveJob?.cancel()
                autosaveJob = null
                saveDraftNowSilently(_state.value.editorValue.text)
                repository.setChapterFinished(chapterId, true)
                _state.update {
                    it.copy(
                        finishBusy = false,
                        finishError = null,
                        error = null,
                        info = "Chapter marked finished. Story so far was not changed."
                    )
                }
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(finishBusy = false, finishError = e.toUiError()) }
            }
        }
    }

    fun reopenChapter() {
        if (_state.value.finishBusy || _state.value.isGenerating) return
        viewModelScope.launch {
            try {
                repository.setChapterFinished(chapterId, false)
                _state.update { it.copy(error = null, info = "Chapter marked as in progress.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = UiError("Could not update the chapter: ${e.message ?: "storage error"}")) }
            }
        }
    }

    fun clearFinishError() {
        _state.update { it.copy(finishError = null) }
    }

    fun generate() = startGeneration(ChapterAction.GENERATE)

    fun regenerate() = startGeneration(ChapterAction.REGENERATE)

    fun continueDraft() = startGeneration(ChapterAction.CONTINUE)

    fun rewriteSelection(start: Int, end: Int, instruction: String) {
        val draft = _state.value.editorValue.text
        if (start < 0 || end > draft.length || start >= end) {
            _state.update { it.copy(error = UiError("Select a passage in the chapter first, then tap Rewrite selection.")) }
            return
        }
        startGeneration(
            action = ChapterAction.REWRITE_SELECTION,
            selectedText = draft.substring(start, end),
            instruction = instruction,
            selectionStart = start,
            selectionEnd = end
        )
    }

    fun stopGeneration() {
        if (!_state.value.isGenerating) return
        stoppedByUser = true
        stopSignal?.complete(Unit)
    }

    private fun updateStreamingEditor(text: String) {
        _state.update {
            it.copy(editorValue = TextFieldValue(text, selection = TextRange(text.length)))
        }
    }

    private fun appendContinuation(base: String, addition: String): String = when {
        base.isEmpty() -> addition
        addition.isEmpty() -> base
        else -> base + addition
    }

    private fun startGeneration(
        action: ChapterAction,
        selectedText: String = "",
        instruction: String = "",
        selectionStart: Int = -1,
        selectionEnd: Int = -1
    ) {
        if (_state.value.isGenerating) return
        generationJob = viewModelScope.launch {
            var started = false
            try {
                val snapshot = _state.value
                val story = snapshot.story
                val chapter = snapshot.chapter
                if (story == null || chapter == null) {
                    _state.update { it.copy(error = UiError("This chapter is no longer available.")) }
                    return@launch
                }
                val purposeStatus = ChapterPurposeCheck.evaluate(chapter, snapshot.beats)
                if (!purposeStatus.ready) {
                    _state.update {
                        it.copy(error = UiError(purposeStatus.warning + " Tap Edit target to set one, or map a beat to this chapter."))
                    }
                    return@launch
                }
                val originalDraft = snapshot.editorValue.text
                if (action == ChapterAction.CONTINUE && originalDraft.isBlank()) {
                    _state.update {
                        it.copy(error = UiError("Continue needs some existing text. Write a few lines or generate the chapter first."))
                    }
                    return@launch
                }
                if (action == ChapterAction.REWRITE_SELECTION) {
                    if (originalDraft.isBlank() || selectedText.isBlank()) {
                        _state.update { it.copy(error = UiError("Select the passage you want to rewrite first.")) }
                        return@launch
                    }
                    if (selectionStart < 0 || selectionEnd > originalDraft.length || selectionStart >= selectionEnd) {
                        _state.update { it.copy(error = UiError("The selection is no longer valid. Select the passage again.")) }
                        return@launch
                    }
                }
                _state.update { it.copy(error = null, info = null, streamPreview = null) }
                val profile = aiService.activeProfile()
                autosaveJob?.cancel()
                autosaveJob = null
                try {
                    saveDraftNowSilently(originalDraft)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update {
                        it.copy(error = UiError("Could not save the current draft before generating: ${e.message ?: "storage error"}. Nothing was generated."))
                    }
                    return@launch
                }
                if (action == ChapterAction.REGENERATE) {
                    val latestText = repository.latestVersionForChapter(chapterId)?.text
                    if (originalDraft.isNotBlank() && latestText != originalDraft) {
                        try {
                            repository.saveVersion(
                                chapterId,
                                originalDraft,
                                VersionKind.EDITED,
                                "Saved automatically before regenerating."
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            throw AiException("Could not save your current draft before regenerating, so nothing was changed: ${e.message ?: "storage error"}")
                        }
                    }
                }
                val previousChapter = snapshot.allChapters.filter { it.number < chapter.number }.maxByOrNull { it.number }
                val previousText = previousChapter?.let { repository.latestTextForChapter(it.id) } ?: ""
                val outcome = ContextBuilder.buildChapterPack(
                    ChapterPackRequest(
                        story = story,
                        chapter = chapter,
                        allSubArcs = snapshot.subArcs,
                        characters = snapshot.characters,
                        places = snapshot.places,
                        continuity = snapshot.continuity,
                        beats = snapshot.beats,
                        scenePlans = snapshot.scenePlans,
                        tryFailGoals = snapshot.tryFailGoals,
                        tryFailAttempts = snapshot.tryFailAttempts,
                        promises = snapshot.promises,
                        allChapters = snapshot.allChapters,
                        previousChapter = previousChapter,
                        previousEndingText = previousText,
                        currentDraft = originalDraft,
                        selectedText = selectedText,
                        rewriteInstruction = instruction,
                        action = action,
                        contextBudget = profile.contextBudget
                    )
                )
                if (outcome is PackOutcome.Failure) {
                    _state.update { it.copy(error = UiError(outcome.message)) }
                    return@launch
                }
                val pack = (outcome as PackOutcome.Success).pack
                val label = when (action) {
                    ChapterAction.GENERATE -> "Writing chapter…"
                    ChapterAction.CONTINUE -> "Continuing…"
                    ChapterAction.REGENERATE -> "Writing a fresh draft…"
                    ChapterAction.REWRITE_SELECTION -> "Rewriting selection…"
                }
                val signal = CompletableDeferred<Unit>()
                stopSignal = signal
                stoppedByUser = false
                started = true
                _state.update {
                    it.copy(
                        isGenerating = true,
                        generatingLabel = label,
                        error = null,
                        info = null,
                        streamPreview = if (action == ChapterAction.REWRITE_SELECTION) "" else null
                    )
                }
                val baseDraft = originalDraft
                val produced = StringBuilder()
                var truncated = false
                var failure: AiException? = null
                var streamFinishedNormally = false
                val streamJob = launch {
                    try {
                        aiService.stream(profile, pack.systemPrompt, pack.userPrompt, pack.outputTokens).collect { chunk ->
                            when (chunk) {
                                is StreamChunk.Text -> {
                                    produced.append(chunk.text)
                                    val partial = produced.toString()
                                    when (action) {
                                        ChapterAction.REWRITE_SELECTION ->
                                            _state.update { it.copy(streamPreview = partial) }
                                        ChapterAction.CONTINUE ->
                                            updateStreamingEditor(appendContinuation(baseDraft, partial))
                                        else ->
                                            updateStreamingEditor(partial)
                                    }
                                }
                                is StreamChunk.Finished -> truncated = chunk.truncated
                            }
                        }
                        streamFinishedNormally = true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: AiException) {
                        failure = e
                    } catch (e: Exception) {
                        failure = AiException(e.message ?: "The provider stream failed.")
                    }
                }
                var stopRequested = false
                select<Unit> {
                    streamJob.onJoin { }
                    signal.onAwait { stopRequested = true }
                }
                if (stopRequested || stoppedByUser) {
                    streamJob.cancelAndJoin()
                }
                val wasStopped = (stopRequested || stoppedByUser) && !streamFinishedNormally
                val partial = produced.toString()
                var finalText: String? = null
                var finalError: UiError? = null
                var finalInfo: String? = null
                try {
                    if (action == ChapterAction.REWRITE_SELECTION) {
                        val replacement = partial.trim()
                        when {
                            wasStopped -> {
                                finalText = originalDraft
                                finalInfo = "Rewrite stopped. The draft was not changed, so no version was added."
                            }
                            failure != null -> {
                                finalText = originalDraft
                                finalError = UiError("${failure.message ?: "The rewrite failed."} The draft was not changed.")
                            }
                            replacement.isEmpty() -> {
                                finalText = originalDraft
                                finalError = UiError("The provider returned no replacement text. The draft was not changed.")
                            }
                            selectionEnd > originalDraft.length -> {
                                finalText = originalDraft
                                finalError = UiError("The draft changed while the selection was being rewritten. The draft was not changed.")
                            }
                            else -> {
                                val newText = originalDraft.substring(0, selectionStart) + replacement + originalDraft.substring(selectionEnd)
                                finalText = newText
                                val version = repository.saveVersion(
                                    chapterId,
                                    newText,
                                    VersionKind.REWRITTEN,
                                    instruction.trim().ifBlank { "Rewrite selected passage" }
                                )
                                lastSavedDraft = newText
                                dirty = false
                                finalInfo = "Rewrote the selected passage and saved version ${version.number}." +
                                    if (truncated) " The reply hit the output limit, so the rewrite may be incomplete." else ""
                            }
                        }
                    } else {
                        val continuation = if (action == ChapterAction.CONTINUE) {
                            appendContinuation(originalDraft, partial)
                        } else {
                            partial
                        }
                        val changed = partial.isNotBlank() && continuation != originalDraft
                        when {
                            wasStopped -> {
                                if (changed) {
                                    finalText = continuation
                                    val version = repository.saveVersion(
                                        chapterId,
                                        continuation,
                                        VersionKind.STOPPED,
                                        "Stopped by user before completion."
                                    )
                                    lastSavedDraft = continuation
                                    dirty = false
                                    finalInfo = "Stopped. The partial draft was saved as version ${version.number}."
                                } else {
                                    finalText = originalDraft
                                    finalInfo = "Stopped before any text arrived. Nothing was saved."
                                }
                            }
                            failure != null -> {
                                if (changed) {
                                    finalText = continuation
                                    val version = repository.saveVersion(
                                        chapterId,
                                        continuation,
                                        VersionKind.STOPPED,
                                        "The stream stopped with an error."
                                    )
                                    lastSavedDraft = continuation
                                    dirty = false
                                    finalError = UiError(
                                        "${failure.message ?: "The stream failed."} The partial text was kept as version ${version.number} and in the draft."
                                    )
                                } else {
                                    finalText = originalDraft
                                    finalError = UiError(failure.message ?: "The provider failed. Nothing was changed.")
                                }
                            }
                            !changed -> {
                                finalText = originalDraft
                                finalError = UiError("The provider returned no text. Nothing was changed.")
                            }
                            else -> {
                                finalText = continuation
                                val kind = when (action) {
                                    ChapterAction.GENERATE -> VersionKind.GENERATED
                                    ChapterAction.REGENERATE -> VersionKind.REGENERATED
                                    ChapterAction.CONTINUE -> VersionKind.CONTINUED
                                    else -> VersionKind.GENERATED
                                }
                                val versionInstruction = if (chapter.steer.isNotBlank()) "Steer: ${chapter.steer.trim()}" else ""
                                val version = repository.saveVersion(chapterId, continuation, kind, versionInstruction)
                                lastSavedDraft = continuation
                                dirty = false
                                val actionWord = when (action) {
                                    ChapterAction.GENERATE -> "Chapter generated and saved"
                                    ChapterAction.REGENERATE -> "Fresh draft saved"
                                    ChapterAction.CONTINUE -> "Continued and saved"
                                    else -> "Saved"
                                }
                                finalInfo = "$actionWord as version ${version.number}." +
                                    if (truncated) " The reply hit the output limit, so it may be shorter than the target." else ""
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    dirty = true
                    finalError = UiError(
                        "Could not save the new version: ${e.message ?: "storage error"}. " +
                            "Your text is on screen but may not be saved yet; tap Save version to retry."
                    )
                }
                finalText?.let { text ->
                    _state.update {
                        it.copy(editorValue = TextFieldValue(text, selection = TextRange(text.length)))
                    }
                }
                _state.update { it.copy(error = finalError, info = finalInfo) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUiError(), info = null) }
            } finally {
                stopSignal = null
                stoppedByUser = false
                if (started) {
                    _state.update {
                        it.copy(isGenerating = false, generatingLabel = null, streamPreview = null)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChapterScreen(
    container: AppContainer,
    storyId: Long,
    chapterId: Long,
    settings: AppSettings,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val viewModel: ChapterViewModel = viewModel(
        key = "chapter-$chapterId",
        factory = viewModelFactory {
            initializer {
                ChapterViewModel(container.storyRepository, container.aiService, storyId, chapterId)
            }
        }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var leaving by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var showRewriteDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.flushForBackground()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val leaveTo: (() -> Unit) -> Unit = { destination ->
        if (!leaving) {
            leaving = true
            scope.launch {
                if (viewModel.prepareToLeave()) {
                    destination()
                } else {
                    leaving = false
                }
            }
        }
    }

    BackHandler(enabled = true) {
        leaveTo(onBack)
    }

    val story = state.story
    val chapter = state.chapter
    val editorText = state.editorValue.text

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = if (chapter != null) "Chapter ${chapter.number}" else "Chapter",
                subtitle = listOfNotNull(
                    chapter?.title?.trim()?.takeIf { it.isNotBlank() },
                    story?.title?.trim()?.takeIf { it.isNotBlank() }
                ).joinToString(" · ").ifBlank { "Chapter editor" },
                onBack = { leaveTo(onBack) },
                actions = {
                    IconButton(
                        onClick = { showVersionsDialog = true },
                        enabled = chapter != null && !state.loading,
                        modifier = Modifier.testTag("chapter_versions_button")
                    ) {
                        Icon(Icons.Filled.History, contentDescription = "Versions (${state.versions.size})")
                    }
                    IconButton(
                        onClick = { showExportDialog = true },
                        enabled = chapter != null && editorText.isNotBlank(),
                        modifier = Modifier.testTag("chapter_export_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Export Markdown")
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.loading -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Loading chapter…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            state.fatalError != null || story == null || chapter == null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        state.fatalError ?: "This chapter is no longer available.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onBack) { Text("Go back") }
                }
            }
            else -> {
                val targetWords = if (chapter.targetWords > 0) chapter.targetWords else story.wordsPerChapter
                val wordCount = remember(editorText) { TextUtils.countWords(editorText) }
                val hasText = editorText.isNotBlank()
                val purposeStatus = ChapterPurposeCheck.evaluate(chapter, state.beats)
                val purposeSet = purposeStatus.ready
                val mappedBeats = BeatSheetOps.mappedToChapter(state.beats, chapter.number)
                val selection = state.editorValue.selection
                val hasSelection = !selection.collapsed &&
                    selection.min >= 0 &&
                    selection.max <= editorText.length
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .imePadding()
                        .padding(horizontal = 16.dp)
                ) {
                    Spacer(Modifier.height(4.dp))
                    ProviderStatusLine(
                        settings = settings,
                        onClick = { leaveTo(onOpenSettings) }
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 6.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    chapter.title.trim().ifBlank { "Untitled chapter" },
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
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
                                TextButton(
                                    onClick = { showTargetDialog = true },
                                    enabled = !state.isGenerating,
                                    modifier = Modifier.testTag("chapter_edit_target")
                                ) { Text("Edit target") }
                            }
                            Text(
                                "Target $targetWords words · POV ${chapter.pov.trim().ifBlank { "not set" }} · " +
                                    chapter.place.trim().ifBlank { "place not set" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!purposeSet) {
                                Text(
                                    purposeStatus.warning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("chapter_purpose_warning")
                                )
                            } else {
                                Text(
                                    if (purposeStatus.fromBeat) {
                                        "Purpose (from beat \"${purposeStatus.beatTitle}\"): ${purposeStatus.effectivePurpose}"
                                    } else {
                                        "Purpose: ${purposeStatus.effectivePurpose}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = if (purposeStatus.fromBeat) {
                                        Modifier.testTag("chapter_purpose_from_beat")
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                            if (mappedBeats.isNotEmpty()) {
                                Text(
                                    "Beat: " + mappedBeats.joinToString("; ") { beat ->
                                        beat.title.trim().ifBlank { "Untitled beat" } + if (beat.isSkipped) " (skipped)" else ""
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("chapter_beat_info")
                                )
                            }
                        }
                    }
                    if (state.error != null) {
                        Spacer(Modifier.height(8.dp))
                        NoticeCard(state.error!!.message, NoticeTone.ERROR, Modifier.testTag("chapter_error"))
                        state.error!!.rawReply?.let {
                            Spacer(Modifier.height(4.dp))
                            RawReplyCard(it)
                        }
                    }
                    if (state.info != null) {
                        Spacer(Modifier.height(8.dp))
                        NoticeCard(state.info!!, NoticeTone.INFO, Modifier.testTag("chapter_info"))
                    }
                    if (state.isGenerating) {
                        Spacer(Modifier.height(8.dp))
                        BusyRow(state.generatingLabel ?: "Working…", Modifier.testTag("chapter_busy"))
                    }
                    if (state.isGenerating && state.streamPreview != null) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(10.dp)
                            ) {
                                Text(
                                    "Replacement preview",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    state.streamPreview!!.ifBlank { "Waiting for text…" },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.editorValue,
                        onValueChange = viewModel::onEditorValueChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("chapter_editor"),
                        readOnly = state.isGenerating,
                        label = { Text(if (state.isGenerating) "Streaming…" else "Chapter draft") },
                        placeholder = {
                            Text(
                                if (!purposeSet) {
                                    "Set a purpose in Edit target, map a beat to this chapter, or write here by hand."
                                } else {
                                    "Write here, or tap ${if (hasText) "Continue or Regenerate" else "Generate chapter"}."
                                }
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Serif,
                            lineHeight = 26.sp,
                            fontSize = 17.sp
                        ),
                        shape = MaterialTheme.shapes.medium
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$wordCount words · target $targetWords",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (state.isGenerating) "Streaming from provider" else "Draft autosaves on this phone",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (state.isGenerating) {
                        Button(
                            onClick = { viewModel.stopGeneration() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("chapter_stop")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Stop")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!hasText) {
                                Button(
                                    onClick = { viewModel.generate() },
                                    enabled = purposeSet,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("chapter_generate")
                                ) { Text("Generate chapter") }
                            } else {
                                Button(
                                    onClick = { viewModel.regenerate() },
                                    enabled = purposeSet,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("chapter_regenerate")
                                ) { Text("Regenerate") }
                                FilledTonalButton(
                                    onClick = { viewModel.continueDraft() },
                                    enabled = purposeSet,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("chapter_continue")
                                ) { Text("Continue") }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.saveManualVersion() },
                                enabled = hasText && !state.isSavingVersion,
                                modifier = Modifier.testTag("chapter_save_version")
                            ) { Text(if (state.isSavingVersion) "Saving…" else "Save version") }
                            if (hasText) {
                                OutlinedButton(
                                    onClick = { showRewriteDialog = true },
                                    enabled = purposeSet && hasSelection && !state.isSavingVersion,
                                    modifier = Modifier.testTag("chapter_rewrite")
                                ) { Text("Rewrite selection") }
                            }
                            if (!chapter.isFinished) {
                                OutlinedButton(
                                    onClick = { showFinishDialog = true },
                                    enabled = hasText,
                                    modifier = Modifier.testTag("chapter_finish")
                                ) { Text("Finish chapter") }
                            } else {
                                OutlinedButton(
                                    onClick = { viewModel.reopenChapter() },
                                    modifier = Modifier.testTag("chapter_reopen")
                                ) { Text("Mark in progress") }
                            }
                        }
                        if (hasText && !hasSelection) {
                            Text(
                                "Select text in the editor to enable Rewrite selection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (showTargetDialog) {
                    TargetEditorDialog(
                        chapter = chapter,
                        subArcs = state.subArcs,
                        defaultWords = story.wordsPerChapter,
                        beats = state.beats,
                        onDismiss = { showTargetDialog = false },
                        onSave = {
                            viewModel.updateTarget(it)
                            showTargetDialog = false
                        },
                        onSuggest = { viewModel.suggestTarget(it) }
                    )
                }
                if (showVersionsDialog) {
                    VersionsDialog(
                        versions = state.versions,
                        canRestore = !state.isGenerating && !state.isSavingVersion,
                        onRestore = { version ->
                            viewModel.restoreVersion(version.id)
                            showVersionsDialog = false
                        },
                        onDismiss = { showVersionsDialog = false }
                    )
                }
                if (showExportDialog) {
                    ExportDialog(
                        storyTitle = story.title,
                        chapterNumber = chapter.number,
                        chapterTitle = chapter.title,
                        chapterPov = chapter.pov,
                        text = editorText,
                        context = context,
                        onDismiss = { showExportDialog = false }
                    )
                }
                if (showFinishDialog) {
                    val providerState = settings.activeProviderState()
                    val providerReady = providerState is ActiveProviderState.Ready
                    val providerName = (providerState as? ActiveProviderState.Ready)?.let { "${it.type.label} · ${it.model}" } ?: ""
                    FinishChapterDialog(
                        chapterNumber = chapter.number,
                        providerReady = providerReady,
                        providerName = providerName,
                        busy = state.finishBusy,
                        error = state.finishError,
                        onDismiss = {
                            if (!state.finishBusy) {
                                showFinishDialog = false
                                viewModel.clearFinishError()
                            }
                        },
                        onFinishWithAi = {
                            viewModel.finishWithAi {
                                showFinishDialog = false
                            }
                        },
                        onFinishWithoutSummary = {
                            viewModel.finishWithoutSummary {
                                showFinishDialog = false
                            }
                        }
                    )
                }
                if (showRewriteDialog) {
                    RewriteDialog(
                        selectedText = editorText.substring(
                            selection.min.coerceIn(0, editorText.length),
                            selection.max.coerceIn(0, editorText.length)
                        ),
                        onDismiss = { showRewriteDialog = false },
                        onConfirm = { instruction ->
                            showRewriteDialog = false
                            viewModel.rewriteSelection(
                                start = selection.min.coerceIn(0, editorText.length),
                                end = selection.max.coerceIn(0, editorText.length),
                                instruction = instruction
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun VersionsDialog(
    versions: List<ChapterVersion>,
    canRestore: Boolean,
    onRestore: (ChapterVersion) -> Unit,
    onDismiss: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Versions (${versions.size})", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Restore adds a new version with that text. Older versions are never deleted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (versions.isEmpty()) {
                    Text(
                        "No versions yet. Generate a chapter or tap Save version to make version 1.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 400.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        versions.forEach { version ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth().testTag("version_item_${version.number}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "Version ${version.number} · ${version.kind}",
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (version.number == versions.first().number) {
                                            Text(
                                                "LATEST",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                    Text(
                                        "${version.wordCount} words · ${timeFormat.format(Date(version.createdAt))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (version.instruction.isNotBlank()) {
                                        Text(
                                            version.instruction,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    val preview = version.text.trim().replace(Regex("\\s+"), " ")
                                    Text(
                                        if (preview.length > 140) preview.take(140).trimEnd() + "…" else preview,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    TextButton(
                                        onClick = { onRestore(version) },
                                        enabled = canRestore,
                                        modifier = Modifier.testTag("restore_version_${version.number}")
                                    ) { Text("Restore this version") }
                                }
                            }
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

@Composable
private fun ExportDialog(
    storyTitle: String,
    chapterNumber: Int,
    chapterTitle: String,
    chapterPov: String,
    text: String,
    context: Context,
    onDismiss: () -> Unit
) {
    val markdown = remember(storyTitle, chapterNumber, chapterTitle, chapterPov, text) {
        MarkdownExporter.chapter(storyTitle, chapterNumber, chapterTitle, chapterPov, text)
    }
    var copied by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export Markdown", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Preview for Chapter $chapterNumber. Copy it, or share the .md file to another app to save it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("export_preview")
                ) {
                    SelectionContainer {
                        Text(
                            markdown,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        if (clipboard == null) {
                            shareError = "Clipboard is not available on this phone."
                        } else {
                            clipboard.setPrimaryClip(ClipData.newPlainText("Chapter Markdown", markdown))
                            copied = true
                            shareError = null
                        }
                    },
                    modifier = Modifier.testTag("export_copy")
                ) { Text(if (copied) "Copied to clipboard" else "Copy Markdown") }
                if (shareError != null) NoticeCard(shareError!!, NoticeTone.ERROR)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    shareError = shareMarkdown(context, markdown, chapterNumber, chapterTitle, storyTitle)
                },
                modifier = Modifier.testTag("export_share")
            ) { Text("Share / save file") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun shareMarkdown(
    context: Context,
    markdown: String,
    chapterNumber: Int,
    chapterTitle: String,
    storyTitle: String
): String? {
    return try {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeStory = storyTitle.trim().replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "story" }.take(40)
        val file = File(dir, "$safeStory-chapter-$chapterNumber.md")
        file.writeText(markdown)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$storyTitle — Chapter $chapterNumber" + if (chapterTitle.isNotBlank()) ": $chapterTitle" else "")
            putExtra(Intent.EXTRA_TEXT, markdown)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share chapter Markdown"))
        null
    } catch (_: ActivityNotFoundException) {
        "No app on this phone can receive the shared Markdown file. Use Copy Markdown instead."
    } catch (e: Exception) {
        "Could not share the Markdown file: ${e.message ?: "unknown error"}"
    }
}

@Composable
private fun FinishChapterDialog(
    chapterNumber: Int,
    providerReady: Boolean,
    providerName: String,
    busy: Boolean,
    error: UiError?,
    onDismiss: () -> Unit,
    onFinishWithAi: () -> Unit,
    onFinishWithoutSummary: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Finish chapter", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Finishing marks Chapter $chapterNumber complete. It can also update the rolling \"Story so far\" summary from this chapter.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (providerReady) {
                    Text(
                        "The AI summary update uses $providerName and is told to use only the previous summary and this chapter. It replaces Story so far; you can edit it afterward.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    NoticeCard(
                        "No ready AI provider. Updating the summary with AI is unavailable. You can mark this chapter finished without changing the summary, edit Story so far by hand in Overview, or set up a provider in Settings.",
                        NoticeTone.WARNING
                    )
                }
                Button(
                    onClick = onFinishWithAi,
                    enabled = providerReady && !busy,
                    modifier = Modifier.fillMaxWidth().testTag("finish_with_ai")
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current
                        )
                        Spacer(Modifier.width(7.dp))
                    }
                    Text("Update summary with AI and finish")
                }
                if (busy) BusyRow("Updating Story so far…")
                OutlinedButton(
                    onClick = onFinishWithoutSummary,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("finish_without_summary")
                ) { Text("Mark finished without changing summary") }
                if (error != null) {
                    NoticeCard(error.message, NoticeTone.ERROR, Modifier.testTag("finish_error"))
                    error.rawReply?.let { RawReplyCard(it) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        }
    )
}

@Composable
private fun RewriteDialog(
    selectedText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var instruction by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rewrite selection", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Only this passage is sent for rewriting. The rest of the chapter is context.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState())
                ) {
                    Text(
                        selectedText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Serif,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                LabeledField(
                    value = instruction,
                    onValueChange = { instruction = it; error = null },
                    label = "Instruction (optional)",
                    placeholder = "e.g. Make it tenser; shorten by half; keep the same facts",
                    singleLine = false,
                    minLines = 2,
                    testTag = "rewrite_instruction"
                )
                if (error != null) NoticeCard(error!!, NoticeTone.ERROR)
                Text(
                    "Stop cancels the rewrite and leaves the draft unchanged. A finished rewrite is saved as a new version.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedText.isBlank()) {
                        error = "Select a passage in the chapter first."
                    } else {
                        onConfirm(instruction)
                    }
                },
                modifier = Modifier.testTag("confirm_rewrite")
            ) { Text("Rewrite selection") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
