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
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.StoryPromise

/**
 * Promise and payoff register. A promise is set up in one chapter and can be tied to the
 * later chapter that pays it off. The continuity check lists promises with no payoff chapter tied.
 */
@Composable
fun PromisesScreen(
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
    var editingPromise by remember { mutableStateOf<StoryPromise?>(null) }

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = "Promise & payoff",
                subtitle = detail?.story?.title ?: "Setups and payoffs",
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
                Text("Loading promises…", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val chapters = current.chapters.sortedBy { it.number }
            val chaptersById = chapters.associateBy { it.id }
            val promises = current.promises.sortedWith(compareBy({ it.createdAt }, { it.id }))

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).testTag("promises_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (message != null) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NoticeCard(
                                message!!.message,
                                NoticeTone.ERROR,
                                Modifier.weight(1f).testTag("promise_error")
                            )
                            TextButton(onClick = { viewModel.clearMessage() }) { Text("Dismiss") }
                        }
                    }
                }
                item {
                    SectionCard(title = "Register a promise and its payoff") {
                        Text(
                            "Register a promise set up in a chapter, then tie it to the later chapter that pays it off. " +
                                "The continuity check warns about registered promises with no payoff chapter tied.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        FilledTonalButton(
                            onClick = {
                                editingPromise = null
                                showDialog = true
                            },
                            enabled = chapters.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().testTag("promise_add")
                        ) { Text("Add promise") }
                        if (chapters.isEmpty()) {
                            Text(
                                "No chapters yet. Add a chapter in the Chapters tab first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("promise_no_chapters")
                            )
                        }
                        Text(
                            "Promises set up in this or an earlier chapter are sent in the chapter AI prompt so the assistant can pay them off.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (promises.isEmpty()) {
                    item {
                        Text(
                            "Nothing found. No promises registered yet. Add a promise set up in a chapter, then tie it to the chapter that pays it off.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("promise_empty")
                        )
                    }
                } else {
                    itemsIndexed(promises, key = { _, promise -> promise.id }) { index, promise ->
                        val setup = chaptersById[promise.setupChapterId]
                        val payoff = promise.payoffChapterId?.let { chaptersById[it] }
                        val paidOff = setup != null && payoff != null && payoff.number > setup.number
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("promise_card_$index")
                                .semantics(mergeDescendants = true) {}
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "“${promise.text.trim()}”",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Set up in " + (setup?.let { "Chapter ${it.number}" } ?: "a deleted chapter"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    if (paidOff) {
                                        "Paid off in Chapter ${payoff!!.number}"
                                    } else {
                                        "Not tied to a payoff chapter yet."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (paidOff) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TextButton(
                                        onClick = {
                                            editingPromise = promise
                                            showDialog = true
                                        },
                                        modifier = Modifier.testTag("promise_edit_$index")
                                    ) { Text("Edit") }
                                    TextButton(
                                        onClick = { viewModel.deletePromise(promise) },
                                        modifier = Modifier.testTag("promise_delete_$index")
                                    ) { Text("Delete") }
                                }
                            }
                        }
                    }
                }
            }

            if (showDialog) {
                val base = editingPromise
                PromiseDialog(
                    promise = base,
                    storyId = storyId,
                    chapters = chapters,
                    onDismiss = {
                        showDialog = false
                        editingPromise = null
                    },
                    onSave = { saved ->
                        viewModel.savePromise(saved)
                        showDialog = false
                        editingPromise = null
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromiseDialog(
    promise: StoryPromise?,
    storyId: Long,
    chapters: List<Chapter>,
    onDismiss: () -> Unit,
    onSave: (StoryPromise) -> Unit
) {
    var text by remember(promise?.id) { mutableStateOf(promise?.text ?: "") }
    var setupChapterId by remember(promise?.id) {
        mutableStateOf(promise?.setupChapterId ?: chapters.firstOrNull()?.id)
    }
    var payoffChapterId by remember(promise?.id) { mutableStateOf(promise?.payoffChapterId) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val setup = chapters.firstOrNull { it.id == setupChapterId }
        if (text.isBlank()) {
            error = "Write the promise in plain English."
            return
        }
        if (setup == null) {
            error = "Choose the chapter where the promise is set up."
            return
        }
        val payoff = payoffChapterId?.let { id -> chapters.firstOrNull { it.id == id } }
        if (payoffChapterId != null && payoff == null) {
            error = "Choose a payoff chapter that exists in this story, or choose Not tied yet."
            return
        }
        if (payoff != null && payoff.number <= setup.number) {
            error = "The payoff chapter must come after the setup chapter (Chapter ${setup.number})."
            return
        }
        error = null
        val saved = promise?.copy(
            text = text.trim(),
            setupChapterId = setup.id,
            payoffChapterId = payoff?.id
        ) ?: StoryPromise(
            storyId = storyId,
            text = text.trim(),
            setupChapterId = setup.id,
            payoffChapterId = payoff?.id
        )
        onSave(saved)
    }

    FormDialog(
        title = if (promise == null) "Add promise" else "Edit promise",
        onDismiss = onDismiss,
        onSave = { save() },
        saveLabel = "Save promise",
        error = error?.let { UiError(it) },
        saveTestTag = "promise_save"
    ) {
        LabeledField(
            value = text,
            onValueChange = { text = it; error = null },
            label = "Promise (required)",
            placeholder = "e.g. I will find the silver key.",
            singleLine = false,
            minLines = 3,
            testTag = "promise_text"
        )
        Text("Set up in chapter", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            chapters.forEach { chapter ->
                FilterChip(
                    selected = setupChapterId == chapter.id,
                    onClick = { setupChapterId = chapter.id; error = null },
                    label = { Text("Chapter ${chapter.number}") },
                    modifier = Modifier.testTag("promise_setup_${chapter.number}")
                )
            }
        }
        Text("Paid off in chapter", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FilterChip(
                selected = payoffChapterId == null,
                onClick = { payoffChapterId = null; error = null },
                label = { Text("Not tied yet") },
                modifier = Modifier.testTag("promise_payoff_none")
            )
            chapters.forEach { chapter ->
                FilterChip(
                    selected = payoffChapterId == chapter.id,
                    onClick = { payoffChapterId = chapter.id; error = null },
                    label = { Text("Chapter ${chapter.number}") },
                    modifier = Modifier.testTag("promise_payoff_${chapter.number}")
                )
            }
        }
        Text(
            "A payoff chapter must come after the setup chapter. Leave it as Not tied yet if the payoff is not planned; the continuity check will list the promise as unpaid.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
