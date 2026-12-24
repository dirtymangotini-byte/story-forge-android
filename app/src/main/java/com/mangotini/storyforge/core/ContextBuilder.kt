package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.Beat
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.CharacterEntity
import com.mangotini.storyforge.data.ContinuityEntry
import com.mangotini.storyforge.data.PlaceEntity
import com.mangotini.storyforge.data.ScenePlan
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryPromise
import com.mangotini.storyforge.data.SubArc
import com.mangotini.storyforge.data.TryFailAttempt
import com.mangotini.storyforge.data.TryFailGoal
import com.mangotini.storyforge.data.TryFailOutcomes
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Conservative, provider-independent token estimate: words * 1.35 (plus a small
 * overhead), with a characters / 3.2 floor so dense text is not underestimated.
 */
object TokenEstimator {
    fun estimate(text: String): Int {
        if (text.isBlank()) return 0
        var words = 0
        var inWord = false
        for (ch in text) {
            if (ch.isWhitespace()) {
                inWord = false
            } else if (!inWord) {
                words++
                inWord = true
            }
        }
        val byWords = ceil(words * 1.35).toInt() + 4
        val byChars = ceil(text.length / 3.2).toInt() + 4
        return maxOf(4, byWords, byChars)
    }

    fun estimateRequest(system: String, user: String): Int = estimate(system) + estimate(user) + 8
}

object ContextBudget {
    fun outputTokensFor(targetWords: Int, contextBudget: Int): Int {
        val desired = ceil(max(50, targetWords) * 1.35 + 80.0).toInt().coerceAtLeast(300)
        val cap = max(256, contextBudget / 2)
        return min(desired, cap)
    }
}

enum class ChapterAction {
    GENERATE,
    CONTINUE,
    REGENERATE,
    REWRITE_SELECTION
}

data class ChapterPackRequest(
    val story: Story,
    val chapter: Chapter,
    val allSubArcs: List<SubArc> = emptyList(),
    val characters: List<CharacterEntity> = emptyList(),
    val places: List<PlaceEntity> = emptyList(),
    val continuity: List<ContinuityEntry> = emptyList(),
    val beats: List<Beat> = emptyList(),
    val scenePlans: List<ScenePlan> = emptyList(),
    val tryFailGoals: List<TryFailGoal> = emptyList(),
    val tryFailAttempts: List<TryFailAttempt> = emptyList(),
    val promises: List<StoryPromise> = emptyList(),
    val allChapters: List<Chapter> = emptyList(),
    val previousChapter: Chapter? = null,
    val previousEndingText: String = "",
    val currentDraft: String = "",
    val selectedText: String = "",
    val rewriteInstruction: String = "",
    val action: ChapterAction,
    val contextBudget: Int
)

data class ContextPack(
    val systemPrompt: String,
    val userPrompt: String,
    val estimatedInputTokens: Int,
    val outputTokens: Int,
    val inputBudget: Int,
    val contextBudget: Int,
    val sectionsIncluded: List<String>,
    val droppedNotes: List<String>
)

sealed interface PackOutcome {
    data class Success(val pack: ContextPack) : PackOutcome
    data class Failure(val message: String) : PackOutcome
}

object ContextBuilder {
    private data class Section(val title: String, val text: String)

    private enum class BibleMode { FULL, SHORT, POV_ONLY, NONE }
    private enum class SummaryMode { FULL, SHORT, NONE }
    private enum class SubArcMode { FULL, COMPACT, NONE }
    private enum class CraftMode { FULL, SHORT, NONE }

    private data class TierPlan(
        val endingTokens: Int,
        val bibleMode: BibleMode,
        val continuityLimit: Int,
        val summaryMode: SummaryMode,
        val subArcMode: SubArcMode,
        val craftMode: CraftMode = CraftMode.FULL
    )

    private fun planFor(tier: Int): TierPlan = when (tier) {
        0 -> TierPlan(700, BibleMode.FULL, Int.MAX_VALUE, SummaryMode.FULL, SubArcMode.FULL, CraftMode.FULL)
        1 -> TierPlan(300, BibleMode.FULL, Int.MAX_VALUE, SummaryMode.FULL, SubArcMode.FULL, CraftMode.FULL)
        2 -> TierPlan(300, BibleMode.SHORT, Int.MAX_VALUE, SummaryMode.FULL, SubArcMode.FULL, CraftMode.FULL)
        3 -> TierPlan(300, BibleMode.POV_ONLY, Int.MAX_VALUE, SummaryMode.FULL, SubArcMode.FULL, CraftMode.FULL)
        4 -> TierPlan(300, BibleMode.POV_ONLY, 4, SummaryMode.FULL, SubArcMode.FULL, CraftMode.FULL)
        5 -> TierPlan(300, BibleMode.POV_ONLY, 2, SummaryMode.FULL, SubArcMode.FULL, CraftMode.SHORT)
        6 -> TierPlan(300, BibleMode.POV_ONLY, 0, SummaryMode.FULL, SubArcMode.FULL, CraftMode.SHORT)
        7 -> TierPlan(300, BibleMode.POV_ONLY, 0, SummaryMode.SHORT, SubArcMode.FULL, CraftMode.SHORT)
        8 -> TierPlan(300, BibleMode.POV_ONLY, 0, SummaryMode.NONE, SubArcMode.FULL, CraftMode.SHORT)
        9 -> TierPlan(300, BibleMode.NONE, 0, SummaryMode.NONE, SubArcMode.FULL, CraftMode.NONE)
        10 -> TierPlan(300, BibleMode.NONE, 0, SummaryMode.NONE, SubArcMode.COMPACT, CraftMode.NONE)
        11 -> TierPlan(0, BibleMode.NONE, 0, SummaryMode.NONE, SubArcMode.COMPACT, CraftMode.NONE)
        else -> TierPlan(0, BibleMode.NONE, 0, SummaryMode.NONE, SubArcMode.NONE, CraftMode.NONE)
    }

    fun buildChapterPack(request: ChapterPackRequest): PackOutcome {
        val story = request.story
        val chapter = request.chapter
        val targetWords = (if (chapter.targetWords > 0) chapter.targetWords else story.wordsPerChapter).coerceAtLeast(50)
        val outputTokens = ContextBudget.outputTokensFor(targetWords, request.contextBudget)
        val inputBudget = request.contextBudget - outputTokens
        val system = systemPrompt(request.action)

        val linkedSubArcs = linkedSubArcs(chapter, request.allSubArcs)
        val draft = request.currentDraft.trim()
        val remainingWords = max(200, targetWords - TextUtils.countWords(draft))
        val instruction = request.rewriteInstruction.trim().ifBlank {
            "Improve the passage without changing its facts or meaning."
        }
        val taskText = when (request.action) {
            ChapterAction.GENERATE ->
                "Write chapter ${chapter.number} from the start. Follow the chapter target and beats. " +
                    "Target about $targetWords words."
            ChapterAction.CONTINUE ->
                "Continue chapter ${chapter.number} from the end of the current draft below. Do not repeat or restart " +
                    "existing text. Write about $remainingWords more words so the chapter reaches roughly $targetWords words."
            ChapterAction.REGENERATE ->
                "Write a fresh new full draft of chapter ${chapter.number} from the start. This is a new attempt, not an edit. " +
                    "Do not copy or mention earlier drafts. Follow the chapter target and beats. Target about $targetWords words."
            ChapterAction.REWRITE_SELECTION ->
                "Rewrite only the selected passage below. Instruction: $instruction " +
                    "Return only the replacement passage, ready to replace the selection. Do not include commentary."
        }

        val chapterTitle = chapter.title.trim()
        val chapterHeading = buildString {
            append("Chapter ${chapter.number}")
            if (chapterTitle.isNotEmpty()) append(": $chapterTitle")
        }
        val purposeStatus = ChapterPurposeCheck.evaluate(chapter, request.beats)
        val mappedBeats = BeatSheetOps.mappedToChapter(request.beats, chapter.number).filter { !it.isSkipped }
        val targetText = buildString {
            appendLine("Story: ${story.title.trim().ifBlank { "(untitled)" }}")
            appendLine(chapterHeading)
            appendLine("Target length: about $targetWords words")
            appendLine("POV: ${chapter.pov.trim().ifBlank { story.pov.trim().ifBlank { "not set" } }}")
            appendLine("Place: ${chapter.place.trim().ifBlank { "not set" }}")
            appendLine("On-page cast: ${chapter.cast.trim().ifBlank { "not set" }}")
            if (purposeStatus.fromBeat) {
                appendLine(
                    "Purpose (must happen, from beat sheet beat \"${purposeStatus.beatTitle}\"): ${purposeStatus.effectivePurpose}"
                )
            } else {
                appendLine("Purpose (must happen): ${purposeStatus.effectivePurpose.ifBlank { "(not set)" }}")
            }
            if (mappedBeats.isNotEmpty()) {
                appendLine(
                    "Beat sheet beats for this chapter: " + mappedBeats.joinToString("; ") { beat ->
                        "\"${beat.title.trim().ifBlank { "Untitled beat" }}\" — ${beat.purpose.trim().ifBlank { "(no purpose written)" }}"
                    }
                )
            }
            appendLine("Beats / scenes: ${chapter.beats.trim().ifBlank { "(not set)" }}")
            val subArcTitles = linkedSubArcs.joinToString(", ") { it.title.trim().ifBlank { "(untitled sub-arc)" } }
            append("Sub-arcs advancing: ${subArcTitles.ifBlank { "(none selected)" }}")
        }

        val guideText = buildString {
            appendLine("Premise: ${story.premise.trim().ifBlank { "(not set)" }}")
            appendLine(
                "Genre: ${story.genre.trim().ifBlank { "(not set)" }} | Tone: ${story.tone.trim().ifBlank { "(not set)" }} | " +
                    "Audience: ${story.audience.trim().ifBlank { "(not set)" }}"
            )
            appendLine(
                "Narrative POV: ${story.pov.trim().ifBlank { "(not set)" }} | Tense: ${story.tense.trim().ifBlank { "(not set)" }} | " +
                    "Structure: ${story.structure.trim().ifBlank { "(not set)" }}"
            )
            appendLine("Setting: ${story.setting.trim().ifBlank { "(not set)" }}")
            appendLine("Overarching story question: ${story.arcQuestion.trim().ifBlank { "(not set)" }}")
            appendLine("Protagonist want: ${story.arcWant.trim().ifBlank { "(not set)" }}")
            appendLine("Protagonist need: ${story.arcNeed.trim().ifBlank { "(not set)" }}")
            appendLine("Theme: ${story.arcTheme.trim().ifBlank { "(not set)" }}")
            appendLine("Promised ending feeling: ${story.arcPromisedFeeling.trim().ifBlank { "(not set)" }}")
            append("What must be true at the end: ${story.arcMustBeTrue.trim().ifBlank { "(not set)" }}")
        }

        val requiredPrefix = mutableListOf(
            Section("[CURRENT TASK]", taskText),
            Section("[CHAPTER TARGET]", targetText.trim()),
            Section("[STORY GUIDE AND ARC GOALS]", guideText.trim())
        )
        if (request.action == ChapterAction.CONTINUE) {
            requiredPrefix += Section(
                "[CURRENT CHAPTER DRAFT — continue from its end, do not repeat it]",
                draft.ifBlank { "(the draft is empty)" }
            )
        }
        if (request.action == ChapterAction.REWRITE_SELECTION) {
            requiredPrefix += Section(
                "[CURRENT CHAPTER DRAFT — context for the rewrite]",
                draft.ifBlank { "(the draft is empty)" }
            )
            requiredPrefix += Section(
                "[SELECTED PASSAGE TO REWRITE — return only its replacement]",
                request.selectedText.trim().ifBlank { "(the selected passage is empty)" }
            )
        }
        val requiredSuffix = if (chapter.steer.isNotBlank()) {
            listOf(Section("[ACTIVE STEER]", chapter.steer.trim()))
        } else {
            emptyList()
        }

        val requiredUser = composePrompt(requiredPrefix + requiredSuffix)
        val requiredTokens = TokenEstimator.estimateRequest(system, requiredUser)
        if (requiredTokens > inputBudget) {
            return PackOutcome.Failure(
                "The required parts of this request need about $requiredTokens input tokens, but the input budget is " +
                    "$inputBudget tokens (context budget ${request.contextBudget} minus $outputTokens reserved for the reply). " +
                    "Raise the context budget in Settings, or shorten the chapter draft, selected passage, or chapter target."
            )
        }

        val bible = buildBible(request, chapter, linkedSubArcs)
        val continuity = dedupeContinuity(request.continuity)
        val summary = story.summary.trim()
        val ending = request.previousEndingText.trim()
        val endingChapterNumber = request.previousChapter?.number
        val chaptersById = (request.allChapters + listOfNotNull(chapter, request.previousChapter))
            .distinctBy { it.id }
            .associateBy { it.id }
        val scenePlans = request.scenePlans
            .filter { it.chapterId == chapter.id }
            .filterNot { SceneSequelTemplate.isEmpty(it) }
            .sortedWith(compareBy({ it.position }, { it.id }))
        val craftSceneFull = sceneSequelLines(scenePlans, compact = false)
        val craftSceneShort = sceneSequelLines(scenePlans, compact = true)
        val craftTryFailFull = tryFailLines(request.tryFailGoals, request.tryFailAttempts, chaptersById, compact = false)
        val craftTryFailShort = tryFailLines(request.tryFailGoals, request.tryFailAttempts, chaptersById, compact = true)
        val craftPromiseFull = promiseLines(request.promises, chapter.number, chaptersById, compact = false)
        val craftPromiseShort = promiseLines(request.promises, chapter.number, chaptersById, compact = true)

        var lastTokens = requiredTokens
        for (tier in 0..12) {
            val plan = planFor(tier)
            val optional = mutableListOf<Section>()
            val notes = mutableListOf<String>()

            // Scene and sequel, try-fail cycles, and the promise register
            val hasScene = scenePlans.isNotEmpty()
            val hasTryFail = request.tryFailGoals.isNotEmpty()
            val hasPromises = request.promises.isNotEmpty()
            when (plan.craftMode) {
                CraftMode.FULL -> {
                    if (hasScene && craftSceneFull.isNotBlank()) {
                        optional += Section("[SCENE AND SEQUEL PLAN FOR THIS CHAPTER]", craftSceneFull)
                    }
                    if (hasTryFail && craftTryFailFull.isNotBlank()) {
                        optional += Section("[TRY-FAIL CYCLES]", craftTryFailFull)
                    }
                    if (hasPromises && craftPromiseFull.isNotBlank()) {
                        optional += Section("[PROMISE AND PAYOFF REGISTER]", craftPromiseFull)
                    }
                }
                CraftMode.SHORT -> {
                    if (hasScene && craftSceneShort.isNotBlank()) {
                        optional += Section("[SCENE AND SEQUEL PLAN FOR THIS CHAPTER]", craftSceneShort)
                    }
                    if (hasTryFail && craftTryFailShort.isNotBlank()) {
                        optional += Section("[TRY-FAIL CYCLES]", craftTryFailShort)
                    }
                    if (hasPromises && craftPromiseShort.isNotBlank()) {
                        optional += Section("[PROMISE AND PAYOFF REGISTER]", craftPromiseShort)
                    }
                    if (hasScene || hasTryFail || hasPromises) {
                        notes += "Scene and sequel plans, try-fail cycles, and the promise register were shortened."
                    }
                }
                CraftMode.NONE -> {
                    if (hasScene) notes += "Scene and sequel plans were omitted because the context budget is full."
                    if (hasTryFail) notes += "Try-fail cycles were omitted because the context budget is full."
                    if (hasPromises) notes += "The promise and payoff register was omitted because the context budget is full."
                }
            }

            // Sub-arcs
            if (linkedSubArcs.isNotEmpty()) {
                when (plan.subArcMode) {
                    SubArcMode.FULL -> optional += Section(
                        "[SUB-ARCS ADVANCING]",
                        linkedSubArcs.joinToString("\n") { subArcLine(it, compact = false) }
                    )
                    SubArcMode.COMPACT -> {
                        optional += Section(
                            "[SUB-ARCS ADVANCING]",
                            linkedSubArcs.joinToString("\n") { subArcLine(it, compact = true) }
                        )
                        notes += "Sub-arc start states and chapter ranges were shortened."
                    }
                    SubArcMode.NONE -> notes += "Sub-arc details were omitted because the context budget is full."
                }
            }

            // Bible
            if (bible.totalEntries > 0) {
                val lines = mutableListOf<String>()
                when (plan.bibleMode) {
                    BibleMode.FULL -> {
                        bible.inPlayCharacters.forEach { lines += characterFull(it) }
                        bible.inPlayPlaces.forEach { lines += placeFull(it) }
                    }
                    BibleMode.SHORT -> {
                        bible.inPlayCharacters.forEach { character ->
                            lines += if (character in bible.povCharacters) characterFull(character)
                            else characterBrief(character)
                        }
                        bible.inPlayPlaces.forEach { place ->
                            lines += if (place in bible.povPlaces) placeFull(place)
                            else placeBrief(place)
                        }
                        notes += "Bible entries for characters not in the point of view were shortened."
                    }
                    BibleMode.POV_ONLY -> {
                        bible.povCharacters.forEach { lines += characterFull(it) }
                        bible.povPlaces.forEach { lines += placeFull(it) }
                        if (lines.size < bible.totalEntries) {
                            notes += "Other bible entries were dropped because the context budget is full."
                        }
                    }
                    BibleMode.NONE -> {
                        notes += "Bible entries were omitted because the context budget is full."
                    }
                }
                if (lines.isNotEmpty()) {
                    optional += Section("[BIBLE ENTRIES IN PLAY]", lines.joinToString("\n"))
                }
            }

            // Continuity
            if (continuity.isNotEmpty()) {
                val kept = continuity.take(min(continuity.size, plan.continuityLimit))
                if (kept.isNotEmpty()) {
                    optional += Section(
                        "[CONTINUITY]",
                        kept.joinToString("\n") { "- [${it.kind.trim().ifBlank { "Fact" }}] ${it.text.trim()}" }
                    )
                }
                if (kept.size < continuity.size) {
                    notes += "Dropped ${continuity.size - kept.size} older continuity entries."
                }
            }

            // Rolling summary
            if (summary.isNotEmpty()) {
                when (plan.summaryMode) {
                    SummaryMode.FULL -> optional += Section("[STORY SO FAR]", summary)
                    SummaryMode.SHORT -> {
                        val current = TokenEstimator.estimate(summary)
                        val shortened = headForTokens(summary, max(60, current * 60 / 100))
                        if (shortened.isNotBlank()) optional += Section("[STORY SO FAR]", shortened)
                        notes += "The story so far summary was shortened."
                    }
                    SummaryMode.NONE -> notes += "The story so far summary was omitted because the context budget is full."
                }
            }

            // Previous ending
            if (ending.isNotEmpty() && plan.endingTokens > 0) {
                val clipped = tailForTokens(ending, plan.endingTokens)
                if (clipped.isNotBlank()) {
                    val title = if (endingChapterNumber != null) {
                        "[PREVIOUS CHAPTER ENDING (Chapter $endingChapterNumber) — verbatim]"
                    } else {
                        "[PREVIOUS CHAPTER ENDING — verbatim]"
                    }
                    optional += Section(title, clipped)
                    if (TokenEstimator.estimate(ending) > plan.endingTokens) {
                        notes += "The previous chapter ending was shortened to its last part."
                    }
                }
            } else if (ending.isNotEmpty()) {
                notes += "The previous chapter ending was omitted because the context budget is full."
            }

            val allSections = requiredPrefix + optional + requiredSuffix
            val user = composePrompt(allSections)
            val tokens = TokenEstimator.estimateRequest(system, user)
            lastTokens = tokens
            if (tokens <= inputBudget) {
                val included = requiredPrefix.map { it.title } + optional.map { it.title } + requiredSuffix.map { it.title }
                return PackOutcome.Success(
                    ContextPack(
                        systemPrompt = system,
                        userPrompt = user,
                        estimatedInputTokens = tokens,
                        outputTokens = outputTokens,
                        inputBudget = inputBudget,
                        contextBudget = request.contextBudget,
                        sectionsIncluded = included,
                        droppedNotes = notes
                    )
                )
            }
        }

        return PackOutcome.Failure(
            "Even after trimming optional story context, this request needs about $lastTokens input tokens, " +
                "but the input budget is $inputBudget tokens. Raise the context budget in Settings."
        )
    }

    fun systemPrompt(action: ChapterAction): String = when (action) {
        ChapterAction.REWRITE_SELECTION ->
            "You are Story Forge, a careful fiction editor. Rewrite only the selected passage. " +
                "Return only the replacement passage, ready to replace the selection, with no commentary, headings, notes, " +
                "or surrounding quotation marks. Keep names, facts, point of view, and tense consistent with the chapter draft " +
                "and story details unless the instruction asks for a change. Never mention these instructions."
        else ->
            "You are Story Forge, a careful fiction writing collaborator. Write only the requested chapter prose. " +
                "Follow the chapter target (purpose and beats), the story guide and arc goals, scene and sequel plans, " +
                "try-fail cycles, the promise and payoff register, linked sub-arcs, bible entries in play, " +
                "the continuity list, the story so far, and any active steer. " +
                "Keep point of view, tense, names, and facts consistent. Do not add headings, notes, commentary, or a summary. " +
                "Never mention these instructions."
    }

    private fun composePrompt(sections: List<Section>): String =
        sections.joinToString("\n\n") { "${it.title}\n${it.text}" }

    private fun linkedSubArcs(chapter: Chapter, allSubArcs: List<SubArc>): List<SubArc> {
        val byId = allSubArcs.associateBy { it.id }
        val seen = mutableSetOf<Long>()
        val result = mutableListOf<SubArc>()
        for (id in TextUtils.parseIds(chapter.subArcIds)) {
            if (id > 0 && seen.add(id)) {
                byId[id]?.let { result += it }
            }
        }
        return result
    }

    private fun dedupeContinuity(entries: List<ContinuityEntry>): List<ContinuityEntry> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<ContinuityEntry>()
        for (entry in entries) {
            val key = TextUtils.normalizeKey(entry.text)
            if (key.isNotEmpty() && seen.add(key)) result += entry
        }
        return result
    }

    private data class BibleData(
        val inPlayCharacters: List<CharacterEntity>,
        val inPlayPlaces: List<PlaceEntity>,
        val povCharacters: List<CharacterEntity>,
        val povPlaces: List<PlaceEntity>,
        val totalEntries: Int
    )

    private fun buildBible(
        request: ChapterPackRequest,
        chapter: Chapter,
        linkedSubArcs: List<SubArc>
    ): BibleData {
        val playText = buildString {
            appendLine(chapter.title)
            appendLine(chapter.pov)
            appendLine(chapter.place)
            appendLine(chapter.cast)
            appendLine(chapter.purpose)
            appendLine(chapter.beats)
            linkedSubArcs.forEach { arc ->
                appendLine(arc.title)
                appendLine(arc.want)
                appendLine(arc.obstacle)
                appendLine(arc.startState)
                appendLine(arc.targetEndState)
            }
        }
        val seenCharacterNames = mutableSetOf<String>()
        val inPlayCharacters = request.characters
            .filter { it.name.isNotBlank() }
            .filter { ch ->
                ch.alwaysInclude || matchesRole(chapter.pov, ch.name) || mentions(playText, ch.name)
            }
            .filter { seenCharacterNames.add(TextUtils.normalizeKey(it.name)) }
        val seenPlaceNames = mutableSetOf<String>()
        val inPlayPlaces = request.places
            .filter { it.name.isNotBlank() }
            .filter { place ->
                place.alwaysInclude || matchesRole(chapter.place, place.name) || mentions(playText, place.name)
            }
            .filter { seenPlaceNames.add(TextUtils.normalizeKey(it.name)) }

        val matchedPovCharacters = inPlayCharacters.filter { matchesRole(chapter.pov, it.name) }
        val povCharacters = when {
            matchedPovCharacters.isNotEmpty() -> matchedPovCharacters
            else -> inPlayCharacters.filter { it.alwaysInclude }
        }
        val matchedPovPlaces = inPlayPlaces.filter { matchesRole(chapter.place, it.name) }
        val povPlaces = when {
            matchedPovPlaces.isNotEmpty() -> matchedPovPlaces
            else -> inPlayPlaces.filter { matchesRole(chapter.pov, it.name) }.ifEmpty { inPlayPlaces.filter { it.alwaysInclude } }
        }
        return BibleData(
            inPlayCharacters = inPlayCharacters,
            inPlayPlaces = inPlayPlaces,
            povCharacters = povCharacters,
            povPlaces = povPlaces,
            totalEntries = inPlayCharacters.size + inPlayPlaces.size
        )
    }

    private fun matchesRole(roleText: String, name: String): Boolean {
        val role = TextUtils.normalizeKey(roleText)
        val candidate = TextUtils.normalizeKey(name)
        if (role.isEmpty() || candidate.isEmpty()) return false
        return role == candidate ||
            role.startsWith("$candidate ") ||
            candidate.startsWith("$role ") ||
            mentions(roleText, name)
    }

    private fun mentions(text: String, name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val pattern = Regex("(?iu)(?<![\\p{L}\\p{N}])${Regex.escape(trimmed)}(?![\\p{L}\\p{N}])")
        return pattern.containsMatchIn(text)
    }

    private fun characterFull(character: CharacterEntity): String {
        val head = buildString {
            append("Character: ${character.name.trim()}")
            if (character.role.isNotBlank()) append(" (${character.role.trim()})")
        }
        val parts = mutableListOf<String>()
        if (character.description.isNotBlank()) parts += character.description.trim()
        if (character.want.isNotBlank()) parts += "Wants: ${character.want.trim()}"
        if (character.need.isNotBlank()) parts += "Needs: ${character.need.trim()}"
        if (character.secret.isNotBlank()) parts += "Secret: ${character.secret.trim()}"
        return if (parts.isEmpty()) "- $head" else "- $head — ${parts.joinToString("; ")}"
    }

    private fun characterBrief(character: CharacterEntity): String {
        val head = buildString {
            append("Character: ${character.name.trim()}")
            if (character.role.isNotBlank()) append(" (${character.role.trim()})")
        }
        val description = character.description.trim().let { if (it.length > 160) it.take(160).trimEnd() + "…" else it }
        return if (description.isEmpty()) "- $head" else "- $head — $description"
    }

    private fun placeFull(place: PlaceEntity): String {
        val description = place.description.trim()
        return if (description.isEmpty()) "- Place: ${place.name.trim()}" else "- Place: ${place.name.trim()} — $description"
    }

    private fun placeBrief(place: PlaceEntity): String {
        val description = place.description.trim().let { if (it.length > 120) it.take(120).trimEnd() + "…" else it }
        return if (description.isEmpty()) "- Place: ${place.name.trim()}" else "- Place: ${place.name.trim()} — $description"
    }

    private fun subArcLine(arc: SubArc, compact: Boolean): String {
        val bits = mutableListOf<String>()
        if (!compact && arc.startState.isNotBlank()) bits += "starts: ${arc.startState.trim()}"
        if (arc.want.isNotBlank()) bits += "want: ${arc.want.trim()}"
        if (arc.obstacle.isNotBlank()) bits += "obstacle: ${arc.obstacle.trim()}"
        if (arc.targetEndState.isNotBlank()) bits += "target end: ${arc.targetEndState.trim()}"
        if (!compact && (arc.startChapter != null || arc.endChapter != null)) {
            bits += "planned chapters: ${arc.startChapter ?: "?"} to ${arc.endChapter ?: "?"}"
        }
        val head = "- ${arc.title.trim().ifBlank { "(untitled sub-arc)" }} (${arc.kind.trim().ifBlank { "Sub-arc" }})"
        return if (bits.isEmpty()) head else "$head — ${bits.joinToString("; ")}"
    }

    private fun sceneSequelLines(plans: List<ScenePlan>, compact: Boolean): String {
        if (plans.isEmpty()) return ""
        return plans.mapIndexed { index, plan ->
            val title = plan.title.trim().ifBlank { "Scene ${index + 1}" }
            val values = SceneSequelTemplate.values(plan)
            if (compact) {
                val bits = SceneSequelTemplate.parts.mapIndexedNotNull { i, part ->
                    values[i].takeIf { it.isNotBlank() }?.let { value -> "${part.label}: $value" }
                }
                "- $title — ${bits.joinToString("; ")}"
            } else {
                buildString {
                    appendLine(title)
                    SceneSequelTemplate.parts.forEachIndexed { i, part ->
                        if (values[i].isNotBlank()) appendLine("- ${part.label}: ${values[i]}")
                    }
                }.trimEnd()
            }
        }.joinToString("\n")
    }

    private fun tryFailLines(
        goals: List<TryFailGoal>,
        attempts: List<TryFailAttempt>,
        chaptersById: Map<Long, Chapter>,
        compact: Boolean
    ): String {
        if (goals.isEmpty()) return ""
        val lines = mutableListOf<String>()
        for (goal in goals.sortedWith(compareBy({ it.createdAt }, { it.id }))) {
            val title = goal.title.trim()
            if (title.isBlank()) continue
            val summary = TryFailCycles.summarize(goal, attempts)
            val warning = TryFailCycles.tooEasyWarning(summary)
            if (compact) {
                val extra = if (warning != null) " — flag: won too easily" else ""
                lines += "- $title — ${TryFailCycles.summaryLine(summary)}$extra"
            } else {
                lines += "Goal: $title — ${TryFailCycles.summaryLine(summary)}"
                TryFailCycles.attemptsFor(goal.id, attempts).forEachIndexed { index, attempt ->
                    val chapterNumber = attempt.chapterId?.let { chaptersById[it]?.number }
                    val where = if (chapterNumber != null) " (Chapter $chapterNumber)" else ""
                    val outcome = attempt.outcome.trim().ifBlank { TryFailOutcomes.FAIL }
                    lines += "  - Try ${index + 1}$where: ${attempt.attempt.trim()} — $outcome"
                }
                if (warning != null) lines += "  Flag: $warning"
            }
        }
        return lines.joinToString("\n")
    }

    private fun promiseLines(
        promises: List<StoryPromise>,
        currentChapter: Int,
        chaptersById: Map<Long, Chapter>,
        compact: Boolean
    ): String {
        if (promises.isEmpty()) return ""
        val lines = mutableListOf<String>()
        for (promise in promises.sortedWith(compareBy({ it.createdAt }, { it.id }))) {
            val text = promise.text.trim()
            if (text.isBlank()) continue
            val setup = chaptersById[promise.setupChapterId]?.number ?: continue
            val payoffNumber = promise.payoffChapterId?.let { chaptersById[it]?.number }?.takeIf { it > setup }
            if (setup > currentChapter && payoffNumber != currentChapter) continue
            val status = when {
                payoffNumber != null -> "payoff tied to Chapter $payoffNumber"
                promise.payoffChapterId != null -> "payoff chapter is not in this story"
                else -> "not paid off yet (no payoff chapter tied)"
            }
            lines += if (compact) {
                "- Chapter $setup: \"$text\" — $status"
            } else {
                val setupLabel = if (setup == currentChapter) "this chapter (Chapter $setup)" else "Chapter $setup"
                "- Promise set up in $setupLabel: \"$text\" — $status"
            }
        }
        return lines.joinToString("\n")
    }

    private fun tailForTokens(text: String, maxTokens: Int): String {
        val trimmed = text.trim()
        if (maxTokens <= 0 || trimmed.isEmpty()) return ""
        if (TokenEstimator.estimate(trimmed) <= maxTokens) return trimmed
        val approxChars = (maxTokens * 3.2).toInt().coerceAtLeast(160)
        var tail = trimmed.takeLast(approxChars)
        val firstSpace = tail.indexOfFirst { it.isWhitespace() }
        if (firstSpace in 0 until tail.length - 1) tail = tail.substring(firstSpace + 1)
        return "…" + tail.trim()
    }

    private fun headForTokens(text: String, maxTokens: Int): String {
        val trimmed = text.trim()
        if (maxTokens <= 0 || trimmed.isEmpty()) return ""
        if (TokenEstimator.estimate(trimmed) <= maxTokens) return trimmed
        val approxChars = (maxTokens * 3.2).toInt().coerceAtLeast(160)
        var head = trimmed.take(approxChars)
        val lastSpace = head.indexOfLast { it.isWhitespace() }
        if (lastSpace > head.length / 2) head = head.substring(0, lastSpace)
        return head.trimEnd().trimEnd(',', ';', ':') + "…"
    }
}
