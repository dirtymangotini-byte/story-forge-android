package com.mangotini.storyforge.core

object TextUtils {
    private val whitespace = Regex("\\s+")

    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(whitespace).count { token -> token.any { it.isLetterOrDigit() } }
    }

    fun parseIds(raw: String): List<Long> =
        raw.split(',').mapNotNull { it.trim().toLongOrNull() }.filter { it > 0L }.distinct()

    fun joinIds(ids: Collection<Long>): String =
        ids.filter { it > 0L }.distinct().joinToString(",")

    fun normalizeKey(text: String): String =
        text.lowercase().replace(whitespace, " ").trim()

    /**
     * Returns the first complete top-level JSON object in [raw], skipping code fences
     * or prose around it. Returns null if no balanced object is found.
     */
    fun extractJsonObject(raw: String): String? {
        var depth = 0
        var start = -1
        var inString = false
        var escaped = false
        for (i in raw.indices) {
            val c = raw[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> {
                    if (depth == 0) start = i
                    depth++
                }
                '}' -> {
                    if (depth > 0) {
                        depth--
                        if (depth == 0 && start >= 0) return raw.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }
}

object MarkdownExporter {
    fun chapter(
        storyTitle: String,
        chapterNumber: Int,
        chapterTitle: String,
        pov: String,
        text: String
    ): String {
        val headingTitle = chapterTitle.trim()
        val heading = buildString {
            append("# ")
            append(storyTitle.trim().ifBlank { "Untitled story" })
            append("\n\n## Chapter ")
            append(chapterNumber)
            if (headingTitle.isNotEmpty()) {
                append(": ")
                append(headingTitle)
            }
        }
        val sections = mutableListOf(heading)
        if (pov.isNotBlank()) sections += "_POV: ${pov.trim()}_"
        sections += text.trim()
        return sections.joinToString("\n\n") + "\n"
    }
}
