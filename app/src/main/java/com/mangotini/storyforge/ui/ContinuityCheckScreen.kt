package com.mangotini.storyforge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mangotini.storyforge.AppContainer
import com.mangotini.storyforge.core.ContinuityAudit
import com.mangotini.storyforge.core.ContinuityReport
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class ContinuityUiState(
    val loading: Boolean = true,
    val story: Story? = null,
    val report: ContinuityReport? = null,
    val error: String? = null
)

class ContinuityCheckViewModel(
    private val repository: StoryRepository,
    private val storyId: Long
) : ViewModel() {
    private val _state = MutableStateFlow(ContinuityUiState())
    val state: StateFlow<ContinuityUiState> = _state

    init {
        viewModelScope.launch {
            repository.observeStoryDetail(storyId).collectLatest { detail ->
                if (detail == null) {
                    _state.value = ContinuityUiState(
                        loading = false,
                        error = "This story is no longer available."
                    )
                    return@collectLatest
                }
                val texts = detail.chapters.associate { chapter ->
                    chapter.id to repository.latestTextForChapter(chapter.id)
                }
                _state.value = ContinuityUiState(
                    loading = false,
                    story = detail.story,
                    report = ContinuityAudit.run(detail, texts)
                )
            }
        }
    }
}

@Composable
fun ContinuityCheckScreen(
    container: AppContainer,
    storyId: Long,
    onBack: () -> Unit
) {
    val viewModel: ContinuityCheckViewModel = viewModel(
        key = "continuity-$storyId",
        factory = viewModelFactory {
            initializer { ContinuityCheckViewModel(container.storyRepository, storyId) }
        }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = "Continuity check",
                subtitle = state.story?.title ?: "From your own text only",
                onBack = onBack
            )
        }
    ) { padding ->
        val report = state.report
        when {
            state.loading -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.size(12.dp))
                    Text("Running continuity checks…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            state.error != null || report == null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        state.error ?: "This story is no longer available.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).testTag("continuity_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    NoticeCard(
                        "This check uses only your own text: your story bible, rolling summary, beat sheet, " +
                            "arc goals, chapter purposes, registered promises, and chapter drafts or versions. It compares " +
                            "words and simple patterns and never writes or invents anything. Read each flag yourself.",
                        NoticeTone.INFO,
                        Modifier.testTag("continuity_intro")
                    )
                }

                // ---- Story bible continuity notes
                item {
                    Text(
                        "Open threads from your story bible",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("continuity_section_bible")
                    )
                }
                if (report.bibleNotes.isEmpty()) {
                    item {
                        Text(
                            "Nothing found. No continuity notes in your story bible yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("continuity_bible_empty")
                        )
                    }
                } else {
                    itemsIndexed(report.bibleNotes) { index, note ->
                        SectionCard(modifier = Modifier.testTag("continuity_bible_$index")) {
                            Row(verticalAlignment = Alignment.Top) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ) {
                                    Text(
                                        note.kind.ifBlank { "Fact" },
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(note.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                // ---- Rolling summary open threads
                item {
                    Text(
                        "Possible open threads in the rolling summary",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("continuity_section_summary")
                    )
                }
                when {
                    !report.summaryPresent -> item {
                        Text(
                            "Nothing found. The rolling summary is empty.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("continuity_summary_empty")
                        )
                    }
                    report.summaryThreads.isEmpty() -> item {
                        Text(
                            "Nothing found. No sentences in your summary look like open questions or promises.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("continuity_summary_empty")
                        )
                    }
                    else -> itemsIndexed(report.summaryThreads) { index, sentence ->
                        SectionCard(modifier = Modifier.testTag("continuity_summary_$index")) {
                            Text("“$sentence”", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Possible open thread quoted from your summary.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // ---- Chapter purposes not tied to an arc goal or beat
                item {
                    Text(
                        "Chapter purposes not tied to an arc goal or beat",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("continuity_section_untied")
                    )
                }
                when {
                    report.chaptersChecked == 0 -> item {
                        Text(
                            "Nothing found. Add chapters to check.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("continuity_untied_empty")
                        )
                    }
                    report.untiedChapters.isEmpty() -> item {
                        Text(
                            "Nothing found. Every chapter purpose is tied to an arc goal, sub-arc, or beat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("continuity_untied_empty")
                        )
                    }
                    else -> items(report.untiedChapters, key = { it.chapterNumber }) { flag ->
                        SectionCard(
                            modifier = Modifier
                                .testTag("continuity_untied_${flag.chapterNumber}")
                                .semantics(mergeDescendants = true) {}
                        ) {
                            Text(
                                "Chapter ${flag.chapterNumber}" +
                                    if (flag.chapterTitle.isNotBlank()) ": ${flag.chapterTitle}" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(flag.message, style = MaterialTheme.typography.bodyMedium)
                            if (flag.purpose.isNotBlank()) {
                                Text(
                                    "Purpose: ${flag.purpose}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // ---- Promises not yet paid off
                item {
                    Text(
                        "Promises not yet paid off",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("continuity_section_promises")
                    )
                }
                val registered = report.registeredPromises
                val unpaidRegistered = registered.filter { !it.paidOff }
                if (registered.isNotEmpty()) {
                    if (unpaidRegistered.isNotEmpty()) {
                        item {
                            Text(
                                "${unpaidRegistered.size} registered promise(s) are not tied to a payoff chapter yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("continuity_registered_summary")
                            )
                        }
                        itemsIndexed(unpaidRegistered) { index, promise ->
                            SectionCard(
                                modifier = Modifier
                                    .testTag("continuity_registered_promise_$index")
                                    .semantics(mergeDescendants = true) {}
                            ) {
                                Text(
                                    "Chapter ${promise.setupChapter}: “${promise.text}”",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    promise.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        item {
                            Text(
                                "Nothing found. All ${registered.size} registered promise(s) are tied to a payoff chapter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("continuity_registered_empty")
                            )
                        }
                    }
                    item {
                        Text(
                            "Promise sentences in chapter text",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.testTag("continuity_section_sentences")
                        )
                    }
                }
                when {
                    report.chaptersWithText == 0 -> item {
                        Text(
                            "Nothing found. No chapter text to check yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("continuity_promises_empty")
                        )
                    }
                    report.unpaidPromises.isEmpty() && report.promisesFound == 0 -> item {
                        Text(
                            "Nothing found. No promise sentences were found in your chapter text.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("continuity_promises_empty")
                        )
                    }
                    report.unpaidPromises.isEmpty() -> item {
                        Text(
                            "Nothing found. ${report.promisesFound} promise sentence(s) found and every one has a matching later chapter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("continuity_promises_empty")
                        )
                    }
                    else -> {
                        item {
                            Text(
                                "${report.unpaidPromises.size} of ${report.promisesFound} promise sentence(s) found " +
                                    "are not yet paid off in a later chapter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("continuity_promises_summary")
                            )
                        }
                        itemsIndexed(report.unpaidPromises) { index, promise ->
                            SectionCard(
                                modifier = Modifier
                                    .testTag("continuity_promise_$index")
                                    .semantics(mergeDescendants = true) {}
                            ) {
                                Text(
                                    "Chapter ${promise.chapterNumber}: “${promise.sentence}”",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    if (promise.keywords.isEmpty()) {
                                        "No key words to search for. Check this promise yourself."
                                    } else {
                                        "No later chapter repeats enough of its key words " +
                                            "(${promise.keywords.joinToString(", ")})."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        "This check looks for promise words such as \"will\", \"promise\", \"swear\", \"must\", " +
                            "\"have to\", and \"one day\" in chapter text. A payoff written with different words can be missed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
