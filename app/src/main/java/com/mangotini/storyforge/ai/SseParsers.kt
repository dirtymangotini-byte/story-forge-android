package com.mangotini.storyforge.ai

import org.json.JSONException
import org.json.JSONObject

sealed interface ParsedEvent {
    data class Delta(val text: String) : ParsedEvent
    data class Finished(val truncated: Boolean) : ParsedEvent
    data class Failed(val message: String) : ParsedEvent
}

interface SsePayloadParser {
    fun parseData(payload: String): List<ParsedEvent>
}

private fun jsonString(obj: JSONObject?, key: String): String? {
    val value = obj?.opt(key)
    return if (value is String && value.isNotBlank()) value else null
}

private fun providerErrorMessage(json: JSONObject): String? {
    val error = json.opt("error")
    val message = when (error) {
        is JSONObject -> jsonString(error, "message") ?: jsonString(error, "type")
        is String -> error.takeIf { it.isNotBlank() }
        else -> jsonString(json, "message")
    }
    return message?.trim()?.takeIf { it.isNotEmpty() }?.let { "Provider error: ${it.take(300)}" }
}

/** Parses one `data:` payload from an OpenAI-compatible chat completions stream. */
class OpenAiStreamParser : SsePayloadParser {
    override fun parseData(payload: String): List<ParsedEvent> {
        val trimmed = payload.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") return emptyList()
        val json = try {
            JSONObject(trimmed)
        } catch (_: JSONException) {
            return listOf(ParsedEvent.Failed("The provider sent a reply that is not valid JSON."))
        }
        providerErrorMessage(json)?.let { return listOf(ParsedEvent.Failed(it)) }
        val choices = json.optJSONArray("choices") ?: return emptyList()
        val choice = choices.optJSONObject(0) ?: return emptyList()
        val events = mutableListOf<ParsedEvent>()
        val delta = choice.optJSONObject("delta")
        val content = delta?.opt("content")
        if (content is String && content.isNotEmpty()) events += ParsedEvent.Delta(content)
        val finish = jsonString(choice, "finish_reason")
        if (finish != null) events += ParsedEvent.Finished(finish == "length")
        return events
    }
}

/** Parses one `data:` payload from an Anthropic Messages streaming response. */
class AnthropicStreamParser : SsePayloadParser {
    private var truncated = false

    override fun parseData(payload: String): List<ParsedEvent> {
        val json = try {
            JSONObject(payload.trim())
        } catch (_: JSONException) {
            return listOf(ParsedEvent.Failed("The provider sent a reply that is not valid JSON."))
        }
        val type = jsonString(json, "type") ?: return emptyList()
        if (type == "error") {
            val error = json.optJSONObject("error")
            val message = jsonString(error, "message") ?: "Anthropic reported an error."
            return listOf(ParsedEvent.Failed("Provider error: ${message.take(300)}"))
        }
        val events = mutableListOf<ParsedEvent>()
        when (type) {
            "content_block_delta" -> {
                val delta = json.optJSONObject("delta")
                if (delta != null && jsonString(delta, "type") == "text_delta") {
                    val text = delta.opt("text")
                    if (text is String && text.isNotEmpty()) events += ParsedEvent.Delta(text)
                }
            }
            "message_delta" -> {
                val delta = json.optJSONObject("delta")
                when (jsonString(delta, "stop_reason")) {
                    "max_tokens", "model_context_window_exceeded" -> {
                        truncated = true
                        events += ParsedEvent.Finished(true)
                    }
                    "refusal" -> {
                        events += ParsedEvent.Failed("Anthropic refused to continue this response.")
                    }
                }
            }
            "message_stop" -> events += ParsedEvent.Finished(truncated)
        }
        return events
    }
}

/** Parses one `data:` payload from a Gemini `streamGenerateContent?alt=sse` response. */
class GeminiStreamParser : SsePayloadParser {
    override fun parseData(payload: String): List<ParsedEvent> {
        val json = try {
            JSONObject(payload.trim())
        } catch (_: JSONException) {
            return listOf(ParsedEvent.Failed("The provider sent a reply that is not valid JSON."))
        }
        providerErrorMessage(json)?.let { return listOf(ParsedEvent.Failed(it)) }
        val feedback = json.optJSONObject("promptFeedback")
        val blockReason = jsonString(feedback, "blockReason")
        if (blockReason != null) {
            return listOf(ParsedEvent.Failed("Gemini blocked the prompt ($blockReason). Nothing was generated."))
        }
        val candidates = json.optJSONArray("candidates") ?: return emptyList()
        val candidate = candidates.optJSONObject(0) ?: return emptyList()
        val events = mutableListOf<ParsedEvent>()
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val thought = part.opt("thought")
                if (thought is Boolean && thought) continue
                val text = part.opt("text")
                if (text is String && text.isNotEmpty()) events += ParsedEvent.Delta(text)
            }
        }
        val finish = jsonString(candidate, "finishReason")
        if (finish != null) {
            when (finish.uppercase()) {
                "STOP" -> events += ParsedEvent.Finished(false)
                "MAX_TOKENS" -> events += ParsedEvent.Finished(true)
                else -> events += ParsedEvent.Failed("Gemini stopped the response ($finish). Nothing more was generated.")
            }
        }
        return events
    }
}
