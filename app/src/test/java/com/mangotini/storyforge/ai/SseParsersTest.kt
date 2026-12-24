package com.mangotini.storyforge.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SseParsersTest {

    @Test
    fun openAiParsesDeltasAndFinishReason() {
        val parser = OpenAiStreamParser()
        val delta = parser.parseData(
            """{"choices":[{"delta":{"content":"Once upon"},"finish_reason":null}]}"""
        )
        assertEquals(listOf(ParsedEvent.Delta("Once upon")), delta)
        val finished = parser.parseData(
            """{"choices":[{"delta":{},"finish_reason":"length"}]}"""
        )
        assertEquals(listOf(ParsedEvent.Finished(true)), finished)
        assertTrue(parser.parseData("[DONE]").isEmpty())
        assertTrue(parser.parseData("""{"choices":[{"delta":{"content":null}}]}""").isEmpty())
    }

    @Test
    fun openAiReportsErrorObject() {
        val parser = OpenAiStreamParser()
        val events = parser.parseData("""{"error":{"message":"bad model"}}""")
        assertEquals(1, events.size)
        assertTrue((events.first() as ParsedEvent.Failed).message.contains("bad model"))
    }

    @Test
    fun anthropicParsesTextAndTruncation() {
        val parser = AnthropicStreamParser()
        val delta = parser.parseData(
            """{"type":"content_block_delta","delta":{"type":"text_delta","text":"Hello"}}"""
        )
        assertEquals(listOf(ParsedEvent.Delta("Hello")), delta)
        val stop = parser.parseData("""{"type":"message_stop"}""")
        assertEquals(listOf(ParsedEvent.Finished(false)), stop)

        val limited = AnthropicStreamParser()
        limited.parseData("""{"type":"content_block_delta","delta":{"type":"text_delta","text":"Part"}}""")
        val truncated = limited.parseData("""{"type":"message_delta","delta":{"stop_reason":"max_tokens"}}""")
        assertEquals(listOf(ParsedEvent.Finished(true)), truncated)
        val error = limited.parseData("""{"type":"error","error":{"message":"overloaded"}}""")
        assertTrue((error.first() as ParsedEvent.Failed).message.contains("overloaded"))
    }

    @Test
    fun geminiSkipsThoughtsAndReportsBlock() {
        val parser = GeminiStreamParser()
        val events = parser.parseData(
            """{"candidates":[{"content":{"parts":[{"text":"secret thought","thought":true},{"text":"Story text"}]}}]}"""
        )
        assertEquals(listOf(ParsedEvent.Delta("Story text")), events)
        val finished = parser.parseData("""{"candidates":[{"content":{"parts":[{"text":" end"}]},"finishReason":"STOP"}]}""")
        assertEquals(listOf(ParsedEvent.Delta(" end"), ParsedEvent.Finished(false)), finished)
        val blocked = parser.parseData("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        assertTrue((blocked.first() as ParsedEvent.Failed).message.contains("blocked"))
        val cut = parser.parseData("""{"candidates":[{"finishReason":"MAX_TOKENS"}]}""")
        assertEquals(listOf(ParsedEvent.Finished(true)), cut)
    }
}
