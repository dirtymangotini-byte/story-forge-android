package com.mangotini.storyforge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextUtilsTest {

    @Test
    fun wordCountIgnoresWhitespaceOnlyTokens() {
        assertEquals(0, TextUtils.countWords("   \n\t "))
        assertEquals(3, TextUtils.countWords("Mira ran. — fast"))
        assertEquals(2, TextUtils.countWords("one\ntwo"))
    }

    @Test
    fun idsAreParsedDedupedAndJoined() {
        assertEquals(listOf(10L, 3L), TextUtils.parseIds("10, 3, 10, bad, -2, 0"))
        assertEquals("10,3", TextUtils.joinIds(listOf(10, 3, 10, -1)))
        assertTrue(TextUtils.parseIds("").isEmpty())
    }

    @Test
    fun extractsFirstBalancedJsonObjectEvenWithBracesInStrings() {
        val raw = """Here: {"purpose":"Use {braces} safely","quote":"He said \"hi\"","nested":{"a":1}} trailing"""
        assertEquals("""{"purpose":"Use {braces} safely","quote":"He said \"hi\"","nested":{"a":1}}""", TextUtils.extractJsonObject(raw))
        assertNull(TextUtils.extractJsonObject("no json here"))
        assertNull(TextUtils.extractJsonObject("{\"unclosed\": true"))
    }

    @Test
    fun markdownExportHasHeadingAndBody() {
        val md = MarkdownExporter.chapter(
            storyTitle = "The Bell Below",
            chapterNumber = 2,
            chapterTitle = "Fresh Rope",
            pov = "Mira",
            text = "  Mira climbed the stairs.  "
        )
        assertEquals(
            "# The Bell Below\n\n## Chapter 2: Fresh Rope\n\n_POV: Mira_\n\nMira climbed the stairs.\n",
            md
        )
        val noTitle = MarkdownExporter.chapter("", 1, "", "", "Text.")
        assertTrue(noTitle.startsWith("# Untitled story\n\n## Chapter 1\n\nText."))
    }
}
