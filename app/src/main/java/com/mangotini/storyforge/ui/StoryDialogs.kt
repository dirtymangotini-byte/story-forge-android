package com.mangotini.storyforge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mangotini.storyforge.ai.ArcGoalProposal
import com.mangotini.storyforge.ai.TargetProposal
import com.mangotini.storyforge.core.TextUtils
import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.CharacterEntity
import com.mangotini.storyforge.data.ContinuityEntry
import com.mangotini.storyforge.data.ContinuityKinds
import com.mangotini.storyforge.data.PlaceEntity
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryChoices
import com.mangotini.storyforge.data.SubArc
import kotlinx.coroutines.launch

data class TargetForm(
    val title: String,
    val pov: String,
    val place: String,
    val cast: String,
    val purpose: String,
    val beats: String,
    val targetWordsText: String,
    val subArcIds: Set<Long>
) {
    fun validationForSave(mappedBeat: Beat? = null): String? {
        if (purpose.isBlank() && mappedBeat == null) {
            return "Write a one-sentence purpose before saving, or map a beat from your beat sheet to this chapter."
        }
        val words = targetWordsText.trim().toIntOrNull()
            ?: return "Target length must be a whole number from 50 to 20,000 words."
        if (words !in 50..20_000) return "Target length must be a whole number from 50 to 20,000 words."
        return null
    }

    fun toChapter(base: Chapter): Chapter? {
        val words = targetWordsText.trim().toIntOrNull() ?: return null
        return base.copy(
            title = title.trim(),
            pov = pov.trim(),
            place = place.trim(),
            cast = cast.trim(),
            purpose = purpose.trim(),
            beats = beats.trim(),
            targetWords = words.coerceIn(50, 20_000),
            subArcIds = TextUtils.joinIds(subArcIds)
        )
    }

    companion object {
        fun from(chapter: Chapter, defaultWords: Int): TargetForm = TargetForm(
            title = chapter.title,
            pov = chapter.pov,
            place = chapter.place,
            cast = chapter.cast,
            purpose = chapter.purpose,
            beats = chapter.beats,
            targetWordsText = (if (chapter.targetWords > 0) chapter.targetWords else defaultWords).toString(),
            subArcIds = TextUtils.parseIds(chapter.subArcIds).toSet()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TargetEditorDialog(
    chapter: Chapter,
    subArcs: List<SubArc>,
    defaultWords: Int,
    beats: List<Beat> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (Chapter) -> Unit,
    onSuggest: suspend (Chapter) -> Result<TargetProposal>
) {
    val scope = rememberCoroutineScope()
    var form by remember(chapter.id) { mutableStateOf(TargetForm.from(chapter, defaultWords)) }
    var error by remember { mutableStateOf<UiError?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var aiBusy by remember { mutableStateOf(false) }
    val mappedBeat = beats
        .filter { !it.isSkipped && it.chapterNumber == chapter.number && it.purpose.isNotBlank() }
        .minWithOrNull(compareBy({ it.position }, { it.id }))

    fun suggest() {
        if (aiBusy) return
        error = null
        notice = null
        val words = form.targetWordsText.trim().toIntOrNull()
        if (words == null || words !in 50..20_000) {
            error = UiError("Target length must be a whole number from 50 to 20,000 words before asking the AI.")
            return
        }
        val candidate = chapter.copy(
            title = form.title.trim(),
            pov = form.pov.trim(),
            place = form.place.trim(),
            cast = form.cast.trim(),
            purpose = form.purpose.trim(),
            beats = form.beats.trim(),
            targetWords = words,
            subArcIds = TextUtils.joinIds(form.subArcIds)
        )
        aiBusy = true
        scope.launch {
            val result = aiCall { onSuggest(candidate).getOrThrow() }
            aiBusy = false
            result.onSuccess { proposal ->
                form = form.copy(
                    title = proposal.title.ifBlank { form.title },
                    pov = proposal.pov.ifBlank { form.pov },
                    place = proposal.place.ifBlank { form.place },
                    cast = proposal.cast.ifBlank { form.cast },
                    purpose = proposal.purpose.ifBlank { form.purpose },
                    beats = proposal.beats.ifBlank { form.beats },
                    subArcIds = proposal.subArcIds.toSet()
                )
                val parts = mutableListOf<String>()
                if (proposal.ignoredSubArcNames.isNotEmpty()) {
                    parts += "Ignored sub-arc names that are not in this story: ${proposal.ignoredSubArcNames.joinToString(", ")}."
                }
                parts += "AI suggestion filled in. Review and edit it before saving."
                notice = parts.joinToString(" ")
            }.onFailure { throwable ->
                error = throwable.toUiError()
            }
        }
    }

    FormDialog(
        title = "Chapter ${chapter.number} target",
        onDismiss = onDismiss,
        onSave = {
            val validation = form.validationForSave(mappedBeat)
            if (validation != null) {
                error = UiError(validation)
            } else {
                error = null
                val updated = form.toChapter(chapter)
                if (updated != null) onSave(updated)
            }
        },
        saveLabel = "Save target",
        saveEnabled = !aiBusy,
        error = error,
        saveTestTag = "target_save"
    ) {
        FilledTonalButton(
            onClick = { suggest() },
            enabled = !aiBusy,
            modifier = Modifier.fillMaxWidth().testTag("target_suggest")
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text(if (aiBusy) "Asking the AI…" else "Suggest with AI")
        }
        if (aiBusy) BusyRow("Asking your provider for a chapter target…")
        if (notice != null) NoticeCard(notice!!, NoticeTone.INFO)
        if (mappedBeat != null) {
            NoticeCard(
                "This chapter is mapped to the beat \"${mappedBeat.title}\". Its plain-English purpose is used if the purpose field is empty: ${mappedBeat.purpose}",
                NoticeTone.INFO,
                Modifier.testTag("target_beat_notice")
            )
        }
        LabeledField(
            value = form.purpose,
            onValueChange = { form = form.copy(purpose = it); error = null },
            label = if (mappedBeat != null) {
                "Purpose — what changes in this chapter (optional: the mapped beat's purpose is used when empty)"
            } else {
                "Purpose — what changes in this chapter (required)"
            },
            placeholder = if (mappedBeat != null) {
                "Leave empty to use the purpose from beat \"${mappedBeat.title}\", or write your own."
            } else {
                "One clear sentence. Generation is blocked while this is blank."
            },
            singleLine = false,
            minLines = 2,
            testTag = "target_purpose"
        )
        LabeledField(
            value = form.beats,
            onValueChange = { form = form.copy(beats = it) },
            label = "Beats / scenes to hit",
            placeholder = "One beat per line, in order.",
            singleLine = false,
            minLines = 3,
            testTag = "target_beats"
        )
        LabeledField(
            value = form.title,
            onValueChange = { form = form.copy(title = it) },
            label = "Chapter title",
            testTag = "target_title"
        )
        LabeledField(
            value = form.pov,
            onValueChange = { form = form.copy(pov = it) },
            label = "Point of view",
            placeholder = "e.g. Mira",
            testTag = "target_pov"
        )
        LabeledField(
            value = form.place,
            onValueChange = { form = form.copy(place = it) },
            label = "Place",
            testTag = "target_place"
        )
        LabeledField(
            value = form.cast,
            onValueChange = { form = form.copy(cast = it) },
            label = "On-page cast",
            placeholder = "Names separated by commas",
            testTag = "target_cast"
        )
        LabeledField(
            value = form.targetWordsText,
            onValueChange = { form = form.copy(targetWordsText = it); error = null },
            label = "Target length (words)",
            supporting = "50 to 20,000. Used to reserve reply space and guide the draft.",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            testTag = "target_words"
        )
        Text("Sub-arcs advancing in this chapter", style = MaterialTheme.typography.titleSmall)
        if (subArcs.isEmpty()) {
            Text(
                "No sub-arcs exist yet. Add them in the Arcs tab, or leave this empty.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                subArcs.forEach { arc ->
                    val selected = arc.id in form.subArcIds
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val next = if (selected) form.subArcIds - arc.id else form.subArcIds + arc.id
                            form = form.copy(subArcIds = next)
                        },
                        label = { Text(arc.title.trim().ifBlank { "Untitled sub-arc" }) }
                    )
                }
            }
        }
    }
}

@Composable
fun StoryMetaDialog(
    story: Story,
    onDismiss: () -> Unit,
    onSave: (Story) -> Unit
) {
    var title by remember { mutableStateOf(story.title) }
    var premise by remember { mutableStateOf(story.premise) }
    var genre by remember { mutableStateOf(story.genre) }
    var tone by remember { mutableStateOf(story.tone) }
    var audience by remember { mutableStateOf(story.audience) }
    var setting by remember { mutableStateOf(story.setting) }
    var pov by remember { mutableStateOf(story.pov) }
    var tense by remember { mutableStateOf(story.tense) }
    var structure by remember { mutableStateOf(story.structure) }
    var targetChaptersText by remember { mutableStateOf(story.targetChapters.toString()) }
    var wordsPerChapterText by remember { mutableStateOf(story.wordsPerChapter.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    FormDialog(
        title = "Edit story details",
        onDismiss = onDismiss,
        onSave = {
            val chapters = targetChaptersText.trim().toIntOrNull()
            val words = wordsPerChapterText.trim().toIntOrNull()
            error = when {
                title.isBlank() -> "Add a story title."
                chapters == null || chapters !in 1..100 -> "Target chapters must be a whole number from 1 to 100."
                words == null || words !in 200..20_000 -> "Words per chapter must be a whole number from 200 to 20,000."
                else -> null
            }
            if (error == null) {
                onSave(
                    story.copy(
                        title = title.trim(),
                        premise = premise.trim(),
                        genre = genre.trim(),
                        tone = tone.trim(),
                        audience = audience.trim(),
                        setting = setting.trim(),
                        pov = pov,
                        tense = tense,
                        structure = structure,
                        targetChapters = chapters!!,
                        wordsPerChapter = words!!
                    )
                )
            }
        },
        saveLabel = "Save details",
        error = error?.let { UiError(it) },
        saveTestTag = "story_meta_save"
    ) {
        LabeledField(value = title, onValueChange = { title = it; error = null }, label = "Story title (required)", testTag = "story_title")
        LabeledField(value = premise, onValueChange = { premise = it }, label = "Premise", singleLine = false, minLines = 3, testTag = "story_premise")
        LabeledField(value = genre, onValueChange = { genre = it }, label = "Genre", testTag = "story_genre")
        LabeledField(value = tone, onValueChange = { tone = it }, label = "Tone", testTag = "story_tone")
        LabeledField(value = audience, onValueChange = { audience = it }, label = "Audience", testTag = "story_audience")
        LabeledField(value = setting, onValueChange = { setting = it }, label = "Setting", singleLine = false, minLines = 2, testTag = "story_setting")
        Text("Narrative point of view", style = MaterialTheme.typography.titleSmall)
        ChoiceChipRow(StoryChoices.povs, pov, { pov = it })
        Text("Tense", style = MaterialTheme.typography.titleSmall)
        ChoiceChipRow(StoryChoices.tenses, tense, { tense = it })
        Text("Structure", style = MaterialTheme.typography.titleSmall)
        ChoiceChipRow(StoryChoices.structures, structure, { structure = it })
        LabeledField(
            value = targetChaptersText,
            onValueChange = { targetChaptersText = it; error = null },
            label = "Target chapters",
            supporting = "1 to 100. Changing this goal does not add or remove chapter targets.",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            testTag = "story_target_chapters"
        )
        LabeledField(
            value = wordsPerChapterText,
            onValueChange = { wordsPerChapterText = it; error = null },
            label = "Default words per chapter",
            supporting = "200 to 20,000. Used for new chapters.",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            testTag = "story_words_per_chapter"
        )
    }
}

@Composable
fun ArcGoalsDialog(
    story: Story,
    providerReady: Boolean,
    providerName: String,
    onDismiss: () -> Unit,
    onSave: (Story) -> Unit,
    onSuggest: suspend () -> Result<ArcGoalProposal>
) {
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf(story.arcQuestion) }
    var want by remember { mutableStateOf(story.arcWant) }
    var need by remember { mutableStateOf(story.arcNeed) }
    var theme by remember { mutableStateOf(story.arcTheme) }
    var feeling by remember { mutableStateOf(story.arcPromisedFeeling) }
    var mustBeTrue by remember { mutableStateOf(story.arcMustBeTrue) }
    var error by remember { mutableStateOf<UiError?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var aiBusy by remember { mutableStateOf(false) }

    fun propose() {
        if (aiBusy) return
        aiBusy = true
        error = null
        notice = null
        scope.launch {
            val result = aiCall { onSuggest().getOrThrow() }
            aiBusy = false
            result.onSuccess { proposal ->
                question = proposal.question
                want = proposal.want
                need = proposal.need
                theme = proposal.theme
                feeling = proposal.promisedFeeling
                mustBeTrue = proposal.mustBeTrue
                notice = if (proposal.missingCount > 0) {
                    "The AI did not know ${proposal.missingCount} field(s), so those fields were left blank. Fill them in yourself or save as is."
                } else {
                    "AI proposal filled in. Review and edit before saving."
                }
            }.onFailure { error = it.toUiError() }
        }
    }

    FormDialog(
        title = "Overarching arc goals",
        onDismiss = onDismiss,
        onSave = {
            onSave(
                story.copy(
                    arcQuestion = question.trim(),
                    arcWant = want.trim(),
                    arcNeed = need.trim(),
                    arcTheme = theme.trim(),
                    arcPromisedFeeling = feeling.trim(),
                    arcMustBeTrue = mustBeTrue.trim()
                )
            )
        },
        saveLabel = "Save arc goals",
        saveEnabled = !aiBusy,
        error = error,
        saveTestTag = "arc_save"
    ) {
        if (providerReady) {
            Text(
                "Suggestions use $providerName. The AI can leave fields blank when the premise is too thin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            NoticeCard(
                "No ready AI provider. Add one in Settings, or fill these in yourself.",
                NoticeTone.WARNING
            )
        }
        FilledTonalButton(
            onClick = { propose() },
            enabled = !aiBusy,
            modifier = Modifier.fillMaxWidth().testTag("arc_suggest")
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text(if (aiBusy) "Asking the AI…" else "Propose with AI")
        }
        if (aiBusy) BusyRow("Asking your provider for arc goals…")
        if (notice != null) NoticeCard(notice!!, NoticeTone.INFO)
        LabeledField(value = question, onValueChange = { question = it }, label = "Overarching story question", singleLine = false, testTag = "arc_question")
        LabeledField(value = want, onValueChange = { want = it }, label = "Protagonist want", singleLine = false, testTag = "arc_want")
        LabeledField(value = need, onValueChange = { need = it }, label = "Protagonist need", singleLine = false, testTag = "arc_need")
        LabeledField(value = theme, onValueChange = { theme = it }, label = "Theme", singleLine = false, testTag = "arc_theme")
        LabeledField(value = feeling, onValueChange = { feeling = it }, label = "Promised ending feeling", singleLine = false, testTag = "arc_feeling")
        LabeledField(value = mustBeTrue, onValueChange = { mustBeTrue = it }, label = "What must be true at the end", singleLine = false, testTag = "arc_must_be_true")
    }
}

@Composable
fun CharacterDialog(
    item: CharacterEntity?,
    storyId: Long,
    onDismiss: () -> Unit,
    onSave: (CharacterEntity) -> Unit
) {
    var name by remember { mutableStateOf(item?.name ?: "") }
    var role by remember { mutableStateOf(item?.role ?: "") }
    var description by remember { mutableStateOf(item?.description ?: "") }
    var want by remember { mutableStateOf(item?.want ?: "") }
    var need by remember { mutableStateOf(item?.need ?: "") }
    var secret by remember { mutableStateOf(item?.secret ?: "") }
    var alwaysInclude by remember { mutableStateOf(item?.alwaysInclude ?: false) }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(
        title = if (item == null) "Add character" else "Edit character",
        onDismiss = onDismiss,
        onSave = {
            if (name.isBlank()) {
                error = "Add a character name."
            } else {
                onSave(
                    CharacterEntity(
                        id = item?.id ?: 0L,
                        storyId = storyId,
                        name = name.trim(),
                        role = role.trim(),
                        description = description.trim(),
                        want = want.trim(),
                        need = need.trim(),
                        secret = secret.trim(),
                        alwaysInclude = alwaysInclude
                    )
                )
            }
        },
        saveLabel = "Save character",
        error = error?.let { UiError(it) },
        saveTestTag = "character_save"
    ) {
        LabeledField(value = name, onValueChange = { name = it; error = null }, label = "Name (required)", testTag = "character_name")
        LabeledField(value = role, onValueChange = { role = it }, label = "Role", placeholder = "e.g. Protagonist, Antagonist, Friend", testTag = "character_role")
        LabeledField(value = description, onValueChange = { description = it }, label = "Description", singleLine = false, minLines = 2, testTag = "character_description")
        LabeledField(value = want, onValueChange = { want = it }, label = "Want", singleLine = false, testTag = "character_want")
        LabeledField(value = need, onValueChange = { need = it }, label = "Need", singleLine = false, testTag = "character_need")
        LabeledField(value = secret, onValueChange = { secret = it }, label = "Secret", singleLine = false, testTag = "character_secret")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Always include in chapter context", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Otherwise this character is included only when named or present in the chapter target.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = alwaysInclude, onCheckedChange = { alwaysInclude = it })
        }
    }
}

@Composable
fun PlaceDialog(
    item: PlaceEntity?,
    storyId: Long,
    onDismiss: () -> Unit,
    onSave: (PlaceEntity) -> Unit
) {
    var name by remember { mutableStateOf(item?.name ?: "") }
    var description by remember { mutableStateOf(item?.description ?: "") }
    var alwaysInclude by remember { mutableStateOf(item?.alwaysInclude ?: false) }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(
        title = if (item == null) "Add place" else "Edit place",
        onDismiss = onDismiss,
        onSave = {
            if (name.isBlank()) {
                error = "Add a place name."
            } else {
                onSave(
                    PlaceEntity(
                        id = item?.id ?: 0L,
                        storyId = storyId,
                        name = name.trim(),
                        description = description.trim(),
                        alwaysInclude = alwaysInclude
                    )
                )
            }
        },
        saveLabel = "Save place",
        error = error?.let { UiError(it) },
        saveTestTag = "place_save"
    ) {
        LabeledField(value = name, onValueChange = { name = it; error = null }, label = "Name (required)", testTag = "place_name")
        LabeledField(value = description, onValueChange = { description = it }, label = "Description", singleLine = false, minLines = 3, testTag = "place_description")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Always include in chapter context", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Otherwise this place is included only when named in the chapter target.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = alwaysInclude, onCheckedChange = { alwaysInclude = it })
        }
    }
}

@Composable
fun SubArcDialog(
    item: SubArc?,
    storyId: Long,
    chapterCount: Int,
    onDismiss: () -> Unit,
    onSave: (SubArc) -> Unit
) {
    var kind by remember { mutableStateOf(item?.kind ?: StoryChoices.subArcKinds.first()) }
    var title by remember { mutableStateOf(item?.title ?: "") }
    var want by remember { mutableStateOf(item?.want ?: "") }
    var obstacle by remember { mutableStateOf(item?.obstacle ?: "") }
    var startState by remember { mutableStateOf(item?.startState ?: "") }
    var endState by remember { mutableStateOf(item?.targetEndState ?: "") }
    var startChapterText by remember { mutableStateOf(item?.startChapter?.toString() ?: "") }
    var endChapterText by remember { mutableStateOf(item?.endChapter?.toString() ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(
        title = if (item == null) "Add sub-arc" else "Edit sub-arc",
        onDismiss = onDismiss,
        onSave = {
            val start = startChapterText.trim().takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: -1 }
            val end = endChapterText.trim().takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: -1 }
            error = when {
                title.isBlank() -> "Add a sub-arc title."
                startChapterText.isNotBlank() && (start == null || start !in 1..200) ->
                    "Planned start chapter must be a whole number from 1 to 200, or leave it blank."
                endChapterText.isNotBlank() && (end == null || end !in 1..200) ->
                    "Planned end chapter must be a whole number from 1 to 200, or leave it blank."
                start != null && end != null && start > end ->
                    "Planned start chapter cannot be after the planned end chapter."
                else -> null
            }
            if (error == null) {
                onSave(
                    SubArc(
                        id = item?.id ?: 0L,
                        storyId = storyId,
                        kind = kind,
                        title = title.trim(),
                        want = want.trim(),
                        obstacle = obstacle.trim(),
                        startState = startState.trim(),
                        targetEndState = endState.trim(),
                        startChapter = start,
                        endChapter = end
                    )
                )
            }
        },
        saveLabel = "Save sub-arc",
        error = error?.let { UiError(it) },
        saveTestTag = "subarc_save"
    ) {
        Text("Kind", style = MaterialTheme.typography.titleSmall)
        ChoiceChipRow(StoryChoices.subArcKinds, kind, { kind = it })
        LabeledField(value = title, onValueChange = { title = it; error = null }, label = "Title (required)", testTag = "subarc_title")
        LabeledField(value = want, onValueChange = { want = it }, label = "What this thread wants", singleLine = false, testTag = "subarc_want")
        LabeledField(value = obstacle, onValueChange = { obstacle = it }, label = "Obstacle", singleLine = false, testTag = "subarc_obstacle")
        LabeledField(value = startState, onValueChange = { startState = it }, label = "State at the start", singleLine = false, testTag = "subarc_start_state")
        LabeledField(value = endState, onValueChange = { endState = it }, label = "Target end state", singleLine = false, testTag = "subarc_end_state")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledField(
                value = startChapterText,
                onValueChange = { startChapterText = it; error = null },
                label = "Start chapter (optional)",
                supporting = "1 to 200",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                testTag = "subarc_start_chapter"
            )
            LabeledField(
                value = endChapterText,
                onValueChange = { endChapterText = it; error = null },
                label = "End chapter (optional)",
                supporting = "1 to 200",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                testTag = "subarc_end_chapter"
            )
        }
        Text(
            if (chapterCount > 0) "The story currently has $chapterCount chapter target(s). Planned chapters are a guide; they do not create chapters."
            else "The story has no chapter targets yet. Planned chapters are a guide only.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ContinuityDialog(
    item: ContinuityEntry?,
    storyId: Long,
    onDismiss: () -> Unit,
    onSave: (ContinuityEntry) -> Unit
) {
    var kind by remember { mutableStateOf(item?.kind ?: ContinuityKinds.ALL.first()) }
    var text by remember { mutableStateOf(item?.text ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(
        title = if (item == null) "Add continuity note" else "Edit continuity note",
        onDismiss = onDismiss,
        onSave = {
            if (text.isBlank()) {
                error = "Write the fact, name, object, or promise to remember."
            } else {
                onSave(
                    ContinuityEntry(
                        id = item?.id ?: 0L,
                        storyId = storyId,
                        kind = kind,
                        text = text.trim(),
                        createdAt = item?.createdAt ?: System.currentTimeMillis()
                    )
                )
            }
        },
        saveLabel = "Save note",
        error = error?.let { UiError(it) },
        saveTestTag = "continuity_save"
    ) {
        Text("Kind", style = MaterialTheme.typography.titleSmall)
        ChoiceChipRow(ContinuityKinds.ALL, kind, { kind = it })
        LabeledField(
            value = text,
            onValueChange = { text = it; error = null },
            label = "Continuity note (required)",
            placeholder = "e.g. Mira's father's key opens the tower door.",
            singleLine = false,
            minLines = 3,
            testTag = "continuity_text"
        )
        Text(
            "Newest notes are kept first when the context budget is tight. AI actions see these notes; the app does not update them automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
