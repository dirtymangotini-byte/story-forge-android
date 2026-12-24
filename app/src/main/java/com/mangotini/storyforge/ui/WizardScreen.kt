package com.mangotini.storyforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mangotini.storyforge.AppContainer
import com.mangotini.storyforge.ai.ActiveProviderState
import com.mangotini.storyforge.ai.AppSettings
import com.mangotini.storyforge.ai.activeProviderState
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryChoices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun WizardScreen(
    container: AppContainer,
    settings: AppSettings,
    onBack: () -> Unit,
    onCreated: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var title by rememberSaveable { mutableStateOf("") }
    var premise by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    var tone by rememberSaveable { mutableStateOf("") }
    var audience by rememberSaveable { mutableStateOf("") }
    var pov by rememberSaveable { mutableStateOf("Third limited") }
    var tense by rememberSaveable { mutableStateOf("Past") }
    var setting by rememberSaveable { mutableStateOf("") }
    var structure by rememberSaveable { mutableStateOf("Three-Act") }
    var targetChaptersText by rememberSaveable { mutableStateOf("12") }
    var wordsPerChapterText by rememberSaveable { mutableStateOf("2500") }
    var arcQuestion by rememberSaveable { mutableStateOf("") }
    var arcWant by rememberSaveable { mutableStateOf("") }
    var arcNeed by rememberSaveable { mutableStateOf("") }
    var arcTheme by rememberSaveable { mutableStateOf("") }
    var arcPromisedFeeling by rememberSaveable { mutableStateOf("") }
    var arcMustBeTrue by rememberSaveable { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var aiBusy by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<UiError?>(null) }
    var aiNotice by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun storyFromForm(): Story = Story(
        title = title.trim(),
        premise = premise.trim(),
        genre = genre.trim(),
        tone = tone.trim(),
        audience = audience.trim(),
        pov = pov,
        tense = tense,
        setting = setting.trim(),
        structure = structure,
        targetChapters = targetChaptersText.trim().toIntOrNull()?.coerceIn(1, 200) ?: 12,
        wordsPerChapter = wordsPerChapterText.trim().toIntOrNull()?.coerceIn(200, 20_000) ?: 2500,
        arcQuestion = arcQuestion.trim(),
        arcWant = arcWant.trim(),
        arcNeed = arcNeed.trim(),
        arcTheme = arcTheme.trim(),
        arcPromisedFeeling = arcPromisedFeeling.trim(),
        arcMustBeTrue = arcMustBeTrue.trim()
    )

    fun validateStep(current: Int): String? = when (current) {
        0 -> if (title.isBlank()) "Add a story title to continue, or choose Start blank." else null
        1 -> {
            val chapters = targetChaptersText.trim().toIntOrNull()
            val words = wordsPerChapterText.trim().toIntOrNull()
            when {
                chapters == null || chapters !in 1..100 ->
                    "Target chapters must be a whole number from 1 to 100."
                words == null || words !in 200..20_000 ->
                    "Words per chapter must be a whole number from 200 to 20,000."
                else -> null
            }
        }
        else -> null
    }

    fun startBlank() {
        if (creating) return
        creating = true
        formError = null
        scope.launch {
            try {
                val id = container.storyRepository.createStory(
                    Story(title = "Untitled story", targetChapters = 1, wordsPerChapter = 2500),
                    chapterCount = 1
                )
                if (id > 0L) onCreated(id) else {
                    creating = false
                    formError = "Could not create the story. Nothing was saved."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                creating = false
                formError = e.message ?: "Could not create the story. Nothing was saved."
            }
        }
    }

    fun createStory() {
        if (creating) return
        formError = validateStep(0) ?: validateStep(1)
        if (formError != null) {
            step = if (title.isBlank()) 0 else 1
            return
        }
        creating = true
        val chapters = targetChaptersText.trim().toIntOrNull()?.coerceIn(1, 100) ?: 12
        val story = storyFromForm()
        scope.launch {
            try {
                val id = container.storyRepository.createStory(story, chapterCount = chapters)
                if (id > 0L) onCreated(id) else {
                    creating = false
                    formError = "Could not create the story. Nothing was saved."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                creating = false
                formError = e.message ?: "Could not create the story. Nothing was saved."
            }
        }
    }

    fun proposeArcGoals() {
        if (aiBusy) return
        if (title.isBlank()) {
            aiError = UiError("Add a story title before asking for arc goals.")
            return
        }
        aiBusy = true
        aiError = null
        aiNotice = null
        scope.launch {
            val result = aiCall { container.aiService.proposeArcGoals(storyFromForm()) }
            aiBusy = false
            result.onSuccess { proposal ->
                arcQuestion = proposal.question
                arcWant = proposal.want
                arcNeed = proposal.need
                arcTheme = proposal.theme
                arcPromisedFeeling = proposal.promisedFeeling
                arcMustBeTrue = proposal.mustBeTrue
                aiNotice = if (proposal.missingCount > 0) {
                    "The AI did not know ${proposal.missingCount} field(s) from your premise, so those fields were left blank. " +
                        "Review and edit them before continuing."
                } else {
                    "AI proposal filled in. Review and edit it before continuing."
                }
            }.onFailure { throwable ->
                aiError = throwable.toUiError()
            }
        }
    }

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = "New story",
                subtitle = "Step ${step + 1} of 4",
                onBack = {
                    if (step > 0) {
                        step--
                        formError = null
                    } else {
                        onBack()
                    }
                },
                actions = {
                    if (step == 0) {
                        TextButton(
                            onClick = { startBlank() },
                            enabled = !creating,
                            modifier = Modifier.testTag("wizard_start_blank")
                        ) {
                            Text("Start blank")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).imePadding()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(4.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((step + 1) / 4f)
                        .height(4.dp)
                        .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (step) {
                    0 -> {
                        Text("The seed of the story", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Even a rough title and a one-line premise are enough. You can edit everything later, " +
                                "or tap Start blank to write without a plan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LabeledField(
                            value = title,
                            onValueChange = { title = it; formError = null },
                            label = "Story title (required)",
                            testTag = "wizard_title"
                        )
                        LabeledField(
                            value = premise,
                            onValueChange = { premise = it },
                            label = "Premise",
                            placeholder = "Who wants what, and what stands in the way?",
                            singleLine = false,
                            minLines = 4,
                            testTag = "wizard_premise"
                        )
                        LabeledField(
                            value = genre,
                            onValueChange = { genre = it },
                            label = "Genre",
                            placeholder = "e.g. Fantasy, Mystery, Romance",
                            testTag = "wizard_genre"
                        )
                        LabeledField(
                            value = tone,
                            onValueChange = { tone = it },
                            label = "Tone",
                            placeholder = "e.g. Wry, dark, hopeful",
                            testTag = "wizard_tone"
                        )
                        LabeledField(
                            value = audience,
                            onValueChange = { audience = it },
                            label = "Audience",
                            placeholder = "e.g. Adult, Young adult",
                            testTag = "wizard_audience"
                        )
                    }
                    1 -> {
                        Text("Voice, world, and shape", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "These guide every AI draft. Use the exact names and voice you want on the page.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("Narrative point of view", style = MaterialTheme.typography.titleSmall)
                        ChoiceChipRow(StoryChoices.povs, pov, { pov = it })
                        Text("Tense", style = MaterialTheme.typography.titleSmall)
                        ChoiceChipRow(StoryChoices.tenses, tense, { tense = it })
                        LabeledField(
                            value = setting,
                            onValueChange = { setting = it },
                            label = "Setting",
                            placeholder = "Where and when the story happens",
                            singleLine = false,
                            minLines = 2,
                            testTag = "wizard_setting"
                        )
                        Text("Structure", style = MaterialTheme.typography.titleSmall)
                        ChoiceChipRow(StoryChoices.structures, structure, { structure = it })
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LabeledField(
                                value = targetChaptersText,
                                onValueChange = { targetChaptersText = it; formError = null },
                                label = "Chapters to plan",
                                supporting = "1 to 100 blank targets",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                testTag = "wizard_target_chapters"
                            )
                            LabeledField(
                                value = wordsPerChapterText,
                                onValueChange = { wordsPerChapterText = it; formError = null },
                                label = "Words per chapter",
                                supporting = "200 to 20,000",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                testTag = "wizard_words_per_chapter"
                            )
                        }
                        Text(
                            "Creating the story adds this many blank chapter targets. You can add, remove, or retarget them later.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    2 -> {
                        Text("Overarching arc goals", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "These six lines stay in every chapter prompt. Fill them in yourself or ask the AI for a proposal to review.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val providerState = settings.activeProviderState()
                        if (providerState is ActiveProviderState.Ready) {
                            Text(
                                "Suggestions use ${providerState.type.label} · ${providerState.model}.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            NoticeCard(
                                "Arc suggestions need a ready AI provider. Add one in Settings, or fill these in yourself.",
                                NoticeTone.WARNING
                            )
                        }
                        FilledTonalButton(
                            onClick = { proposeArcGoals() },
                            enabled = !aiBusy,
                            modifier = Modifier.fillMaxWidth().testTag("wizard_ai_arcs")
                        ) {
                            if (aiBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = LocalContentColor.current
                                )
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(7.dp))
                            Text(if (aiBusy) "Asking the AI…" else "Propose with AI")
                        }
                        if (aiNotice != null) NoticeCard(aiNotice!!, NoticeTone.INFO)
                        if (aiError != null) {
                            NoticeCard(aiError!!.message, NoticeTone.ERROR)
                            aiError!!.rawReply?.let { RawReplyCard(it) }
                        }
                        LabeledField(
                            value = arcQuestion,
                            onValueChange = { arcQuestion = it },
                            label = "Overarching story question",
                            singleLine = false,
                            testTag = "wizard_arc_question"
                        )
                        LabeledField(
                            value = arcWant,
                            onValueChange = { arcWant = it },
                            label = "Protagonist want",
                            singleLine = false,
                            testTag = "wizard_arc_want"
                        )
                        LabeledField(
                            value = arcNeed,
                            onValueChange = { arcNeed = it },
                            label = "Protagonist need",
                            singleLine = false,
                            testTag = "wizard_arc_need"
                        )
                        LabeledField(
                            value = arcTheme,
                            onValueChange = { arcTheme = it },
                            label = "Theme",
                            singleLine = false,
                            testTag = "wizard_arc_theme"
                        )
                        LabeledField(
                            value = arcPromisedFeeling,
                            onValueChange = { arcPromisedFeeling = it },
                            label = "Promised ending feeling",
                            singleLine = false,
                            testTag = "wizard_arc_feeling"
                        )
                        LabeledField(
                            value = arcMustBeTrue,
                            onValueChange = { arcMustBeTrue = it },
                            label = "What must be true at the end",
                            singleLine = false,
                            testTag = "wizard_arc_must_be_true"
                        )
                    }
                    else -> {
                        Text("Review your story", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Nothing is sent to a provider when you create the story. AI calls happen only when you tap an AI action.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SectionCard(title = "Story plan") {
                            ReviewRow("Title", title.trim())
                            ReviewRow("Premise", premise.trim().ifBlank { "Not set" })
                            ReviewRow("Genre / Tone", listOf(genre.trim(), tone.trim()).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Not set" })
                            ReviewRow("Audience", audience.trim().ifBlank { "Not set" })
                            ReviewRow("POV / Tense", "$pov · $tense")
                            ReviewRow("Setting", setting.trim().ifBlank { "Not set" })
                            ReviewRow("Structure", structure)
                            ReviewRow("Chapters", "${targetChaptersText.trim()} target chapters · ${wordsPerChapterText.trim()} words each")
                        }
                        SectionCard(title = "Arc goals") {
                            ReviewRow("Story question", arcQuestion.trim().ifBlank { "Not set" })
                            ReviewRow("Protagonist want", arcWant.trim().ifBlank { "Not set" })
                            ReviewRow("Protagonist need", arcNeed.trim().ifBlank { "Not set" })
                            ReviewRow("Theme", arcTheme.trim().ifBlank { "Not set" })
                            ReviewRow("Promised ending feeling", arcPromisedFeeling.trim().ifBlank { "Not set" })
                            ReviewRow("Must be true at the end", arcMustBeTrue.trim().ifBlank { "Not set" })
                        }
                        Text(
                            "Creating the story adds ${targetChaptersText.trim()} blank chapter ${if (targetChaptersText.trim() == "1") "target" else "targets"}. " +
                                "Chapter generation is blocked until a chapter has a purpose.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (formError != null) {
                        NoticeCard(formError!!, NoticeTone.ERROR, Modifier.testTag("wizard_error"))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (step > 0) {
                            OutlinedButton(
                                onClick = {
                                    step--
                                    formError = null
                                },
                                enabled = !creating,
                                modifier = Modifier.weight(1f).testTag("wizard_back")
                            ) { Text("Back") }
                        }
                        if (step < 3) {
                            Button(
                                onClick = {
                                    formError = validateStep(step)
                                    if (formError == null) {
                                        step++
                                        aiError = null
                                    }
                                },
                                enabled = !creating,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("wizard_next")
                            ) { Text(if (step == 2) "Review" else "Next") }
                        } else {
                            Button(
                                onClick = { createStory() },
                                enabled = !creating,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("wizard_create")
                            ) {
                                if (creating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = LocalContentColor.current
                                    )
                                    Spacer(Modifier.width(7.dp))
                                }
                                Text(if (creating) "Creating…" else "Create story")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Normal)
    }
}
