package com.mangotini.storyforge.ai

import com.mangotini.storyforge.core.TextUtils
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.SubArc
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class PromptParts(val system: String, val user: String)

data class ArcGoalProposal(
    val question: String,
    val want: String,
    val need: String,
    val theme: String,
    val promisedFeeling: String,
    val mustBeTrue: String,
    val missingCount: Int
)

data class TargetProposal(
    val title: String,
    val pov: String,
    val place: String,
    val cast: String,
    val purpose: String,
    val beats: String,
    val subArcIds: List<Long>,
    val ignoredSubArcNames: List<String>
)

object AiPrompts {

    private const val ARC_SYSTEM = "You help a novelist plan a story. Use only the premise and details provided. " +
        "Return exactly six labelled lines, one per line, with no heading, bullets, or commentary:\n" +
        "STORY_QUESTION: ...\n" +
        "PROTAGONIST_WANT: ...\n" +
        "PROTAGONIST_NEED: ...\n" +
        "THEME: ...\n" +
        "PROMISED_ENDING_FEELING: ...\n" +
        "MUST_BE_TRUE_AT_END: ...\n" +
        "If a field cannot be answered from the details given, write UNKNOWN on that line. Never invent facts."

    private const val TARGET_SYSTEM = "You propose one chapter target for a novelist. Use only the story details given. " +
        "Return only a JSON object with these exact keys: \"title\", \"pov\", \"place\", \"cast\", \"purpose\", \"beats\", \"subArcs\". " +
        "\"purpose\" must be one clear sentence about what changes in this chapter. " +
        "\"beats\" must be 3 to 6 short lines separated by newline characters. " +
        "\"cast\" is a comma-separated list of character names from the character list. " +
        "\"subArcs\" is an array of sub-arc titles copied exactly from the sub-arc list, or []. " +
        "If there is not enough story detail to propose a purpose, return only {\"error\":\"NOT ENOUGH STORY DETAIL\"}. " +
        "Do not add commentary."

    private const val SUMMARY_SYSTEM = "You maintain a rolling summary called \"Story so far\" for a novelist. " +
        "Use only facts stated in the previous summary and the new chapter. Do not invent names, events, or details. " +
        "If the chapter adds nothing new, keep the previous summary. Write 100 to 250 words in plain prose, past tense, " +
        "focused on what changed and what is unresolved. Return only the summary text with no heading, notes, or commentary."

    fun arcGoals(story: Story): PromptParts {
        val user = buildString {
            appendLine("Title: ${story.title.trim().ifBlank { "(untitled)" }}")
            appendLine("Premise: ${story.premise.trim().ifBlank { "(not set)" }}")
            appendLine("Genre: ${story.genre.trim().ifBlank { "(not set)" }}")
            appendLine("Tone: ${story.tone.trim().ifBlank { "(not set)" }}")
            appendLine("Audience: ${story.audience.trim().ifBlank { "(not set)" }}")
            appendLine("Setting: ${story.setting.trim().ifBlank { "(not set)" }}")
            appendLine("POV: ${story.pov.ifBlank { "(not set)" }}; Tense: ${story.tense.ifBlank { "(not set)" }}")
            appendLine("Structure: ${story.structure.ifBlank { "(not set)" }}")
            appendLine("Target: ${story.targetChapters} chapters, about ${story.wordsPerChapter} words each")
            appendLine()
            append("Propose the overarching arc goals for this story.")
        }
        return PromptParts(ARC_SYSTEM, user)
    }

    fun parseArcGoals(raw: String): ArcGoalProposal {
        val fieldAliases = linkedMapOf(
            "STORY_QUESTION" to listOf("STORY_QUESTION", "STORY QUESTION"),
            "PROTAGONIST_WANT" to listOf("PROTAGONIST_WANT", "PROTAGONIST WANT"),
            "PROTAGONIST_NEED" to listOf("PROTAGONIST_NEED", "PROTAGONIST NEED"),
            "THEME" to listOf("THEME"),
            "PROMISED_ENDING_FEELING" to listOf(
                "PROMISED_ENDING_FEELING",
                "PROMISED ENDING FEELING",
                "PROMISED_FEELING",
                "ENDING_FEELING"
            ),
            "MUST_BE_TRUE_AT_END" to listOf(
                "MUST_BE_TRUE_AT_END",
                "MUST BE TRUE AT END",
                "WHAT_MUST_BE_TRUE_AT_END"
            )
        )
        val values = mutableMapOf<String, String>()
        var sawAnyLabel = false
        val unknownWords = setOf("UNKNOWN", "N/A", "NA", "NONE", "NOT SET", "TBD", "NOT KNOWN", "UNSURE")
        for (line in raw.lines()) {
            var cleaned = line.trim().trimStart('-', '*', '•', ' ')
            cleaned = cleaned.replace("**", "").replace("__", "")
            cleaned = cleaned.replace(Regex("^\\d+[.)]\\s*"), "")
            for ((field, aliases) in fieldAliases) {
                if (values.containsKey(field)) continue
                val matched = aliases.firstOrNull { alias ->
                    cleaned.startsWith(alias, ignoreCase = true)
                } ?: continue
                sawAnyLabel = true
                val value = cleaned.substring(matched.length)
                    .trimStart(':', '-', '–', '—', '=', ' ')
                    .trim()
                    .trim('"')
                if (value.isNotBlank() && value.uppercase() !in unknownWords) {
                    values[field] = value
                }
                break
            }
        }
        if (!sawAnyLabel || values.isEmpty()) {
            throw AiParseException("The AI reply did not contain usable arc goals. Nothing was changed.", raw)
        }
        fun pick(field: String): String = values[field].orEmpty()
        val missing = fieldAliases.keys.count { pick(it).isBlank() }
        return ArcGoalProposal(
            question = pick("STORY_QUESTION"),
            want = pick("PROTAGONIST_WANT"),
            need = pick("PROTAGONIST_NEED"),
            theme = pick("THEME"),
            promisedFeeling = pick("PROMISED_ENDING_FEELING"),
            mustBeTrue = pick("MUST_BE_TRUE_AT_END"),
            missingCount = missing
        )
    }

    fun target(
        story: Story,
        subArcs: List<SubArc>,
        existingChapters: List<Chapter>,
        chapter: Chapter
    ): PromptParts {
        val user = buildString {
            appendLine("Story title: ${story.title.trim().ifBlank { "(untitled)" }}")
            appendLine("Premise: ${story.premise.trim().ifBlank { "(not set)" }}")
            appendLine("Genre: ${story.genre.trim().ifBlank { "(not set)" }}; Tone: ${story.tone.trim().ifBlank { "(not set)" }}")
            appendLine("Setting: ${story.setting.trim().ifBlank { "(not set)" }}")
            appendLine("Narrative POV: ${story.pov.ifBlank { "(not set)" }}; Tense: ${story.tense.ifBlank { "(not set)" }}")
            appendLine("Structure: ${story.structure.ifBlank { "(not set)" }}")
            appendLine("Overarching story question: ${story.arcQuestion.trim().ifBlank { "(not set)" }}")
            appendLine("Protagonist want: ${story.arcWant.trim().ifBlank { "(not set)" }}")
            appendLine("Protagonist need: ${story.arcNeed.trim().ifBlank { "(not set)" }}")
            appendLine("Theme: ${story.arcTheme.trim().ifBlank { "(not set)" }}")
            appendLine("Promised ending feeling: ${story.arcPromisedFeeling.trim().ifBlank { "(not set)" }}")
            appendLine("What must be true at the end: ${story.arcMustBeTrue.trim().ifBlank { "(not set)" }}")
            appendLine()
            appendLine("Characters:")
            appendLine("(none)")
            // Characters are supplied by the caller through this extra section via prompt context.
            appendLine()
            appendLine("Sub-arcs:")
            if (subArcs.isEmpty()) {
                appendLine("(none)")
            } else {
                subArcs.forEach { appendLine("- ${it.title.trim().ifBlank { "(untitled)" }} (${it.kind.trim().ifBlank { "Sub-arc" }})") }
            }
            appendLine()
            val earlierCount = (existingChapters.size - 10).coerceAtLeast(0)
            if (earlierCount > 0) {
                appendLine("Chapters already targeted: ${existingChapters.size} total. Showing the latest 10:")
            } else {
                appendLine("Chapters already targeted: ${existingChapters.size}")
            }
            existingChapters.takeLast(10).forEach { c ->
                val bits = buildString {
                    append("Chapter ${c.number}")
                    if (c.title.isNotBlank()) append(": ${c.title.trim()}")
                    if (c.purpose.isNotBlank()) append(" — purpose: ${c.purpose.trim()}")
                }
                appendLine(bits)
            }
            appendLine()
            appendLine("Target chapter: Chapter ${chapter.number}. Planned length: about ${chapter.targetWords} words.")
            if (chapter.title.isNotBlank()) appendLine("Current title: ${chapter.title.trim()}")
            if (chapter.purpose.isNotBlank()) appendLine("Current purpose: ${chapter.purpose.trim()}")
            if (chapter.beats.isNotBlank()) appendLine("Current beats: ${chapter.beats.trim()}")
            if (chapter.pov.isNotBlank()) appendLine("Current POV: ${chapter.pov.trim()}")
            if (chapter.place.isNotBlank()) appendLine("Current place: ${chapter.place.trim()}")
            if (chapter.cast.isNotBlank()) appendLine("Current cast: ${chapter.cast.trim()}")
            appendLine()
            append("Propose the chapter target as the JSON object described in the instructions.")
        }
        return PromptParts(TARGET_SYSTEM, user)
    }

    fun targetWithBible(
        story: Story,
        subArcs: List<SubArc>,
        existingChapters: List<Chapter>,
        chapter: Chapter,
        characterLines: List<String>,
        placeLines: List<String>
    ): PromptParts {
        val base = target(story, subArcs, existingChapters, chapter)
        val bibleBlock = buildString {
            appendLine("Characters:")
            if (characterLines.isEmpty()) appendLine("(none)") else characterLines.forEach { appendLine("- $it") }
            appendLine("Places:")
            if (placeLines.isEmpty()) appendLine("(none)") else placeLines.forEach { appendLine("- $it") }
        }
        val user = base.user.replace("Characters:\n(none)\n", bibleBlock)
        return PromptParts(base.system, user)
    }

    fun parseTarget(raw: String, subArcs: List<SubArc>): TargetProposal {
        val jsonText = TextUtils.extractJsonObject(raw)
            ?: throw AiParseException("The AI reply was not valid JSON. Nothing was changed.", raw)
        val json = try {
            JSONObject(jsonText)
        } catch (_: JSONException) {
            throw AiParseException("The AI reply was not valid JSON. Nothing was changed.", raw)
        }
        val error = optString(json, "error")
        if (!error.isNullOrBlank()) {
            if (error.contains("NOT ENOUGH", ignoreCase = true)) {
                throw AiParseException(
                    "The AI says there is not enough story detail to suggest a target. Add a premise, bible entries, or sub-arcs, or write the target yourself.",
                    raw
                )
            }
            throw AiParseException("The AI could not suggest a chapter target: ${error.take(240)}", raw)
        }
        val purpose = optString(json, "purpose")?.trim().orEmpty()
        if (purpose.isBlank()) {
            throw AiParseException("The AI reply had no chapter purpose. Nothing was changed.", raw)
        }
        val beats = when (val value = json.opt("beats")) {
            is JSONArray -> (0 until value.length()).mapNotNull { i ->
                (value.opt(i) as? String)?.trim()?.takeIf { it.isNotEmpty() }
            }.joinToString("\n")
            is String -> value.trim()
            else -> ""
        }
        val cast = when (val value = json.opt("cast")) {
            is JSONArray -> (0 until value.length()).mapNotNull { i ->
                (value.opt(i) as? String)?.trim()?.takeIf { it.isNotEmpty() }
            }.joinToString(", ")
            is String -> value.trim()
            else -> ""
        }
        val rawSubArcs = json.opt("subArcs") ?: json.opt("sub_arcs")
        val requestedSubArcs: List<String> = when (rawSubArcs) {
            is JSONArray -> (0 until rawSubArcs.length()).mapNotNull { i ->
                (rawSubArcs.opt(i) as? String)?.trim()?.takeIf { it.isNotEmpty() }
            }
            is String -> rawSubArcs.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            else -> emptyList()
        }
        val matchedIds = mutableListOf<Long>()
        val ignoredNames = mutableListOf<String>()
        for (name in requestedSubArcs) {
            val cleaned = name.trim().trim('"', '\'')
            val byTitle = subArcs.firstOrNull { it.title.trim().equals(cleaned, ignoreCase = true) }
            val byId = cleaned.toLongOrNull()?.let { id -> subArcs.firstOrNull { it.id == id } }
            val hit = byTitle ?: byId
            if (hit != null) {
                if (hit.id !in matchedIds) matchedIds += hit.id
            } else {
                ignoredNames += cleaned
            }
        }
        return TargetProposal(
            title = optString(json, "title")?.trim().orEmpty(),
            pov = optString(json, "pov")?.trim().orEmpty(),
            place = (optString(json, "place") ?: optString(json, "setting"))?.trim().orEmpty(),
            cast = cast,
            purpose = purpose,
            beats = beats,
            subArcIds = matchedIds,
            ignoredSubArcNames = ignoredNames
        )
    }

    fun summary(story: Story, finishedChapter: Chapter, chapterText: String): PromptParts {
        val user = buildString {
            appendLine("Story: ${story.title.trim().ifBlank { "(untitled)" }}")
            appendLine("Previous story so far:")
            appendLine(story.summary.trim().ifBlank { "(empty)" })
            appendLine()
            appendLine("New chapter: Chapter ${finishedChapter.number}" + if (finishedChapter.title.isNotBlank()) ": ${finishedChapter.title.trim()}" else "")
            if (finishedChapter.purpose.isNotBlank()) appendLine("Chapter purpose: ${finishedChapter.purpose.trim()}")
            appendLine("Chapter text:")
            appendLine(chapterText.trim())
            appendLine()
            append("Write the updated story so far.")
        }
        return PromptParts(SUMMARY_SYSTEM, user)
    }

    fun parseSummary(raw: String): String {
        var lines = raw.trim().lines()
        if (lines.size >= 2 && lines.first().trim().startsWith("```") && lines.last().trim() == "```") {
            lines = lines.drop(1).dropLast(1)
        }
        val text = lines.joinToString("\n").trim()
        if (text.isEmpty()) throw AiParseException("The AI returned an empty summary. Nothing was changed.", raw)
        return text
    }

    private fun optString(json: JSONObject, key: String): String? {
        val value = json.opt(key)
        return if (value is String) value else null
    }
}
