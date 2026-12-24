package com.mangotini.storyforge.ai

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

const val DEFAULT_CONTEXT_BUDGET = 8192
const val MIN_CONTEXT_BUDGET = 1024
const val MAX_CONTEXT_BUDGET = 200_000

enum class ProviderType(val label: String, val tabLabel: String) {
    OPENAI("OpenAI-compatible", "OpenAI-compatible"),
    ANTHROPIC("Anthropic", "Anthropic"),
    GEMINI("Google Gemini", "Gemini")
}

data class ProviderSettings(
    val type: ProviderType,
    val baseUrl: String = "",
    val model: String = "",
    val contextBudget: Int = DEFAULT_CONTEXT_BUDGET,
    val allowLocalHttp: Boolean = false,
    val hasKey: Boolean = false
)

data class AppSettings(
    val active: ProviderType? = null,
    val providers: Map<ProviderType, ProviderSettings> = ProviderType.entries.associateWith { ProviderSettings(it) }
) {
    fun provider(type: ProviderType): ProviderSettings = providers[type] ?: ProviderSettings(type)
}

data class ProviderProfile(
    val type: ProviderType,
    val baseUrl: String,
    val model: String,
    val apiKey: String?,
    val contextBudget: Int,
    val allowLocalHttp: Boolean
)

sealed interface ActiveProviderState {
    data object None : ActiveProviderState
    data class NotReady(val type: ProviderType, val problem: String) : ActiveProviderState
    data class Ready(val type: ProviderType, val model: String, val contextBudget: Int) : ActiveProviderState
}

class AiException(message: String) : Exception(message)

/** The provider replied with something the app could not use. [rawReply] is shown to the user. */
class AiParseException(message: String, val rawReply: String) : Exception(message)

sealed interface StreamChunk {
    data class Text(val text: String) : StreamChunk
    data class Finished(val truncated: Boolean) : StreamChunk
}

sealed interface UrlResult {
    data class Valid(val normalizedBaseUrl: String) : UrlResult
    data class Invalid(val message: String) : UrlResult
}

object ProviderValidator {

    fun settingsProblem(
        type: ProviderType,
        baseUrl: String,
        model: String,
        contextBudget: Int,
        allowLocalHttp: Boolean,
        hasKey: Boolean
    ): String? {
        if (model.isBlank()) return "Enter a model name."
        if (contextBudget < MIN_CONTEXT_BUDGET) {
            return "Context budget must be at least $MIN_CONTEXT_BUDGET tokens."
        }
        if (contextBudget > MAX_CONTEXT_BUDGET) {
            return "Context budget must be $MAX_CONTEXT_BUDGET tokens or less."
        }
        if (type == ProviderType.OPENAI) {
            when (val result = validateBaseUrl(baseUrl, allowLocalHttp)) {
                is UrlResult.Invalid -> return result.message
                is UrlResult.Valid -> Unit
            }
        }
        if (type != ProviderType.OPENAI && !hasKey) return "Enter an API key."
        return null
    }

    fun validateBaseUrl(raw: String, allowLocalHttp: Boolean): UrlResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return UrlResult.Invalid("Base URL is required. For OpenAI this is usually https://api.openai.com/v1.")
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return UrlResult.Invalid("Enter a full URL starting with https:// (or http:// for a local server).")
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return UrlResult.Invalid("Do not put a key or password in the URL. Use the API key field instead.")
        }
        if (parsed.scheme != "https" && parsed.scheme != "http") {
            return UrlResult.Invalid("Use https:// (or http:// for a local server).")
        }
        if (parsed.scheme == "http") {
            if (!allowLocalHttp) {
                return UrlResult.Invalid(
                    "This address uses HTTP. Turn on \"Allow local HTTP\" only for Ollama or LM Studio on your local network."
                )
            }
            if (!isLocalHost(parsed.host)) {
                return UrlResult.Invalid(
                    "Local HTTP is only allowed for local network addresses. Use HTTPS for this address."
                )
            }
        }
        if (parsed.query != null || parsed.fragment != null) {
            return UrlResult.Invalid("Remove the ?query or #fragment from the base URL.")
        }
        val normalized = parsed.newBuilder().query(null).fragment(null).build().toString().trimEnd('/')
        return UrlResult.Valid(normalized)
    }

    fun isLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().trim('[', ']').trimEnd('.')
        if (h.isEmpty()) return false
        if (h == "localhost" || h == "127.0.0.1" || h == "::1") return true
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { part ->
                part.isNotEmpty() && part.all(Char::isDigit) && (part.toIntOrNull() ?: -1) in 0..255
            }
        ) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return a == 10 ||
                a == 127 ||
                (a == 192 && b == 168) ||
                (a == 172 && b in 16..31) ||
                (a == 169 && b == 254)
        }
        if (h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) return true
        // Single-label names such as "ollama-box" are only reachable on a home network.
        return !h.contains('.') && h.all { it.isLetterOrDigit() || it == '-' }
    }
}

fun AppSettings.activeProviderState(): ActiveProviderState {
    val type = active ?: return ActiveProviderState.None
    val provider = provider(type)
    val problem = ProviderValidator.settingsProblem(
        type = type,
        baseUrl = provider.baseUrl,
        model = provider.model,
        contextBudget = provider.contextBudget,
        allowLocalHttp = provider.allowLocalHttp,
        hasKey = provider.hasKey
    )
    return if (problem != null) {
        ActiveProviderState.NotReady(type, problem)
    } else {
        ActiveProviderState.Ready(type, provider.model, provider.contextBudget)
    }
}
