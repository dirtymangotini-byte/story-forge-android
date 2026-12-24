package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.StoryDetail

/** One open continuity note from the user's story bible. */
data class OpenContinuityItem(val kind: String, val text: String)

/** A chapter whose purpose is not tied to any arc goal, sub-arc, or mapped beat. */
data class UntiedChapter(
    val chapterNumber: Int,
    val chapterTitle: String,
    val purpose: String,
    val message: String
)

/** A possible promise sentence from a chapter that no later chapter seems to pay off. */
data class UnpaidPromise(
    val chapterNumber: Int,
    val sentence: String,
    val keywords: List<String>
)

/** A promise the user registered in the promise and payoff register. */
data class RegisteredPromiseStatus(
    val setupChapter: Int,
    val payoffChapter: Int?,
    val text: String,
    val paidOff: Boolean,
    val message: String
)

data class ContinuityReport(
    val bibleNotes: List<OpenContinuityItem>,
    val summaryPresent: Boolean,
    val summaryThreads: List<String>,
    val chaptersChecked: Int,
    val untiedChapters: List<UntiedChapter>,
    val chaptersWithText: Int,
    val promisesFound: Int,
    val paidPromises: Int,
    val unpaidPromises: List<UnpaidPromise>,
    val registeredPromises: List<RegisteredPromiseStatus>
)

/**
 * Continuity checks from the user's own text only. No AI, no network, no invented facts.
 *
 * The checks are plain word and pattern checks:
 * - Story bible continuity notes are listed as open threads.
 * - Rolling summary sentences with question marks or open-thread words are listed as
 *   possible open threads, quoted exactly as written.
 * - A chapter counts as tied when a beat is mapped to it, or when its purpose shares a
 *   key word with an arc goal or sub-arc. Otherwise it is flagged.
 * - Promise sentences (future tense or commitment words) in a chapter's latest text are
 *   checked against later chapters. A promise counts as paid off when a later chapter
 *   repeats at least half of its key words. This is a word check and can miss a payoff
 *   written with different words; the screen says so plainly.
 */
object ContinuityAudit {

    private val STOPWORDS = setOf(
        "a", "an", "the", "and", "or", "but", "if", "then", "than", "so", "because", "as", "of", "to",
        "in", "on", "at", "by", "for", "with", "from", "into", "onto", "over", "under", "about", "after",
        "before", "between", "through", "during", "without", "within", "up", "down", "out", "off", "again",
        "i", "me", "my", "mine", "myself", "you", "your", "yours", "yourself", "he", "him", "his", "himself",
        "she", "her", "hers", "herself", "it", "its", "itself", "we", "us", "our", "ours", "ourselves", "they",
        "them", "their", "theirs", "themselves", "this", "that", "these", "those", "here", "there", "who",
        "whom", "whose", "which", "what", "where", "when", "why", "how", "whether", "while", "am", "is", "are",
        "was", "were", "be", "been", "being", "have", "has", "had", "having", "do", "does", "did", "doing",
        "done", "will", "would", "shall", "should", "can", "could", "may", "might", "must", "not", "no", "never",
        "ever", "all", "any", "both", "each", "few", "more", "most", "other", "some", "such", "only", "own",
        "same", "too", "very", "just", "now", "also", "still", "yet", "already",
        "i'll", "we'll", "you'll", "he'll", "she'll", "they'll", "it'll", "won't", "can't", "don't", "doesn't",
        "didn't", "isn't", "aren't", "wasn't", "weren't", "haven't", "hasn't", "hadn't", "wouldn't", "couldn't",
        "shouldn't", "mustn't",
        "promise", "promised", "promises", "swear", "swore", "sworn", "vow", "vowed", "vows", "owe", "owes",
        "owed", "word", "cross", "heart", "guarantee", "guaranteed", "going", "gonna", "gotta", "one", "day",
        "someday", "wait", "please"
    )

    private val PROMISE_CUES = listOf(
        "promise", "promised", "swear", "swore", "sworn", "vow", "vowed", "will", "shall", "must",
        "have to", "has to", "need to", "needs to", "going to", "gonna", "one day", "someday",
        "wait for me", "i owe", "owe you", "my word", "cross my heart", "guarantee"
    )

    private val OPEN_CUES = listOf(
        "still", "not yet", "hasn't", "has not", "haven't", "have not", "hadn't", "had not", "never",
        "unanswered", "unresolved", "unknown", "must", "need to", "needs to", "needed to", "has to",
        "have to", "promise", "promised", "swore", "sworn", "vow", "vowed", "waiting", "waits",
        "remains", "remained", "mystery", "secret", "wonder", "wondered", "wonders", "whether",
        "will", "someday", "one day"
    )

    private val QUESTION_START = Regex("""^(who|what|where|when|why|how)\b""", RegexOption.IGNORE_CASE)
    private val TOKEN = Regex("""[\p{L}\p{N}']+""")
    private val SENTENCE_BREAK = Regex("""(?<=[.!?])\s+""")

    fun run(detail: StoryDetail, chapterTexts: Map<Long, String>): ContinuityReport {
        val story = detail.story
        val bibleNotes = detail.continuity
            .filter { it.text.isNotBlank() }
            .map { OpenContinuityItem(it.kind.ifBlank { "Fact" }, it.text.trim()) }

        val summary = story.summary.trim()
        val summaryThreads = if (summary.isBlank()) {
            emptyList()
        } else {
            splitSentences(summary).filter { looksOpen(it) }
        }

        val chapters = detail.chapters.sortedBy { it.number }
        val arcTexts = buildList {
            add(story.arcQuestion)
            add(story.arcWant)
            add(story.arcNeed)
            add(story.arcTheme)
            add(story.arcPromisedFeeling)
            add(story.arcMustBeTrue)
            detail.subArcs.forEach { arc ->
                add(arc.title)
                add(arc.want)
                add(arc.obstacle)
                add(arc.startState)
                add(arc.targetEndState)
            }
        }.map { it.trim() }.filter { it.isNotBlank() }
        val arcKeywords = arcTexts.flatMap { keywords(it) }.toSet()

        val untied = mutableListOf<UntiedChapter>()
        for (chapter in chapters) {
            val mapped = detail.beats
                .filter { !it.isSkipped && it.chapterNumber == chapter.number }
                .sortedWith(compareBy({ it.position }, { it.id }))
            val activeBeat = mapped.firstOrNull()
            val own = chapter.purpose.trim()
            val effective = own.ifBlank { mapped.firstOrNull { it.purpose.isNotBlank() }?.purpose?.trim().orEmpty() }
            val label = "Chapter ${chapter.number}"
            if (effective.isBlank()) {
                untied += UntiedChapter(
                    chapterNumber = chapter.number,
                    chapterTitle = chapter.title.trim(),
                    purpose = "",
                    message = "$label has no purpose yet. It is not tied to any arc goal or beat."
                )
                continue
            }
            if (activeBeat != null) continue
            val shared = keywords(effective).intersect(arcKeywords)
            if (shared.isNotEmpty()) continue
            val detailText = if (arcTexts.isEmpty()) {
                " No arc goals or sub-arcs are set yet."
            } else {
                " It does not share key words with your arc goals or sub-arcs, and no beat is mapped to it."
            }
            untied += UntiedChapter(
                chapterNumber = chapter.number,
                chapterTitle = chapter.title.trim(),
                purpose = effective,
                message = "$label's purpose is not tied to any arc goal or beat.$detailText"
            )
        }

        val chaptersWithText = chapters.count { !chapterTexts[it.id].isNullOrBlank() }
        var promisesFound = 0
        var paidPromises = 0
        val unpaid = mutableListOf<UnpaidPromise>()
        for (index in chapters.indices) {
            val chapter = chapters[index]
            val text = chapterTexts[chapter.id].orEmpty()
            if (text.isBlank()) continue
            val laterTokens = chapters.drop(index + 1)
                .flatMap { keywords(chapterTexts[it.id].orEmpty()) }
                .toSet()
            for (sentence in splitSentences(text)) {
                if (!looksLikePromise(sentence)) continue
                promisesFound++
                val keys = keywords(sentence)
                val matched = keys.filter { it in laterTokens }
                val paidOff = keys.isNotEmpty() && matched.isNotEmpty() && matched.size * 2 >= keys.size
                if (paidOff) {
                    paidPromises++
                } else {
                    unpaid += UnpaidPromise(
                        chapterNumber = chapter.number,
                        sentence = sentence.trim().take(400),
                        keywords = keys
                    )
                }
            }
        }

        val chapterById = chapters.associateBy { it.id }
        val registeredPromises = detail.promises.mapNotNull { promise ->
            val setup = chapterById[promise.setupChapterId] ?: return@mapNotNull null
            val text = promise.text.trim()
            if (text.isBlank()) return@mapNotNull null
            val payoff = promise.payoffChapterId?.let { chapterById[it] }
            val payoffNumber = payoff?.number
            val paidOff = payoffNumber != null && payoffNumber > setup.number
            val message = when {
                promise.payoffChapterId == null ->
                    "Set up in Chapter ${setup.number}. No payoff chapter is tied yet."
                payoff == null ->
                    "Set up in Chapter ${setup.number}. The payoff chapter is no longer in this story."
                !paidOff ->
                    "Set up in Chapter ${setup.number}. The payoff chapter must come after the setup chapter."
                else ->
                    "Set up in Chapter ${setup.number}. Payoff tied to Chapter $payoffNumber."
            }
            RegisteredPromiseStatus(
                setupChapter = setup.number,
                payoffChapter = if (paidOff) payoffNumber else null,
                text = text,
                paidOff = paidOff,
                message = message
            )
        }

        return ContinuityReport(
            bibleNotes = bibleNotes,
            summaryPresent = summary.isNotBlank(),
            summaryThreads = summaryThreads,
            chaptersChecked = chapters.size,
            untiedChapters = untied,
            chaptersWithText = chaptersWithText,
            promisesFound = promisesFound,
            paidPromises = paidPromises,
            unpaidPromises = unpaid,
            registeredPromises = registeredPromises
        )
    }

    /** Sentences split on end punctuation and new lines. */
    fun splitSentences(text: String): List<String> =
        text.replace('\n', ' ').replace('\r', ' ')
            .split(SENTENCE_BREAK)
            .map { it.trim() }
            .filter { it.any { ch -> ch.isLetterOrDigit() } }

    /** True when the sentence carries a future-tense or commitment word. */
    fun looksLikePromise(sentence: String): Boolean {
        val lower = sentence.lowercase()
        return PROMISE_CUES.any { cue -> containsCue(lower, cue) }
    }

    /** True when a summary sentence carries a question mark or an open-thread word. */
    fun looksOpen(sentence: String): Boolean {
        val trimmed = sentence.trim()
        if (trimmed.endsWith("?")) return true
        val lower = trimmed.lowercase()
        if (QUESTION_START.containsMatchIn(lower)) return true
        return OPEN_CUES.any { cue -> containsCue(lower, cue) }
    }

    /** Significant lowercase stems used to compare the user's own sentences. */
    fun keywords(text: String): List<String> {
        val result = LinkedHashSet<String>()
        for (match in TOKEN.findAll(text)) {
            val raw = match.value.lowercase()
            if (raw in STOPWORDS) continue
            val stemmed = stem(raw)
            if (stemmed.length < 3) continue
            if (stemmed in STOPWORDS) continue
            result += stemmed
        }
        return result.toList()
    }

    private fun containsCue(lowerSentence: String, cue: String): Boolean =
        Regex("""(?<![\p{L}\p{N}'])${Regex.escape(cue)}(?![\p{L}\p{N}'])""").containsMatchIn(lowerSentence)

    private fun stem(raw: String): String {
        var word = raw
        if (word.endsWith("'s")) word = word.dropLast(2)
        word = word.replace("'", "")
        return when {
            word.length > 5 && word.endsWith("ing") -> word.dropLast(3)
            word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
            word.length > 4 && word.endsWith("ed") -> word.dropLast(2)
            word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
            else -> word
        }
    }
}
