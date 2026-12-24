package com.mangotini.storyforge.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException

/**
 * Talks to exactly one provider per call: OpenAI-compatible, Anthropic, or Gemini.
 * API keys are sent only in request headers to that provider. Nothing is logged.
 */
class AiClient(
    private val http: OkHttpClient = defaultClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(profile: ProviderProfile): String = withContext(Dispatchers.IO) {
        try {
            when (profile.type) {
                ProviderType.OPENAI -> testOpenAi(profile)
                ProviderType.ANTHROPIC -> testAnthropic(profile)
                ProviderType.GEMINI -> testGemini(profile)
            }
        } catch (e: AiException) {
            throw e
        } catch (e: IOException) {
            throw AiException(networkMessage(profile, e))
        } catch (e: Exception) {
            throw AiException("Could not test the connection: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun stream(profile: ProviderProfile, system: String, user: String, maxTokens: Int): Flow<StreamChunk> = callbackFlow {
        val activeCall = AtomicReference<Call?>(null)
        val parser: SsePayloadParser = when (profile.type) {
            ProviderType.OPENAI -> OpenAiStreamParser()
            ProviderType.ANTHROPIC -> AnthropicStreamParser()
            ProviderType.GEMINI -> GeminiStreamParser()
        }
        var finished = false

        fun emit(chunk: StreamChunk): Boolean {
            val result = trySend(chunk)
            if (result.isFailure) activeCall.get()?.cancel()
            return result.isSuccess
        }

        fun handleLine(line: String): AiException? {
            if (finished) return null
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith(":")) return null
            if (!trimmed.startsWith("data:")) return null
            val payload = trimmed.removePrefix("data:").trim()
            if (payload.isEmpty()) return null
            if (profile.type == ProviderType.OPENAI && payload == "[DONE]") {
                finished = true
                emit(StreamChunk.Finished(false))
                return null
            }
            for (event in parser.parseData(payload)) {
                when (event) {
                    is ParsedEvent.Delta -> emit(StreamChunk.Text(event.text))
                    is ParsedEvent.Finished -> {
                        finished = true
                        emit(StreamChunk.Finished(event.truncated))
                    }
                    is ParsedEvent.Failed -> return AiException(event.message)
                }
            }
            return null
        }

        fun startStream(profileToUse: ProviderProfile, useCompletionTokens: Boolean) {
            val request = try {
                buildStreamRequest(profileToUse, system, user, maxTokens, useCompletionTokens)
            } catch (e: AiException) {
                close(e)
                return
            }
            val call = http.newCall(request)
            activeCall.set(call)
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (call.isCanceled()) {
                        close()
                    } else {
                        close(AiException(networkMessage(profileToUse, e)))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        if (!resp.isSuccessful) {
                            val errorBody = resp.body?.string().orEmpty().take(8000)
                            if (profileToUse.type == ProviderType.OPENAI &&
                                resp.code == 400 &&
                                !useCompletionTokens &&
                                errorBody.contains("max_tokens", ignoreCase = true)
                            ) {
                                startStream(profileToUse, useCompletionTokens = true)
                            } else {
                                close(AiException(httpErrorMessage(profileToUse, resp.code, errorBody)))
                            }
                            return
                        }
                        try {
                            val body = resp.body ?: run {
                                close(AiException("The provider returned an empty response."))
                                return
                            }
                            val source = body.source()
                            while (!finished && !call.isCanceled()) {
                                val line = source.readUtf8Line() ?: break
                                val error = handleLine(line)
                                if (error != null) {
                                    close(error)
                                    return
                                }
                            }
                            if (!finished && !call.isCanceled()) {
                                finished = true
                                emit(StreamChunk.Finished(false))
                            }
                            close()
                        } catch (e: IOException) {
                            if (call.isCanceled()) close() else close(AiException(networkMessage(profileToUse, e)))
                        } catch (e: AiException) {
                            close(e)
                        } catch (e: Exception) {
                            close(AiException("Could not read the provider response: ${e.message ?: e.javaClass.simpleName}"))
                        }
                    }
                }
            })
        }

        startStream(profile, useCompletionTokens = false)
        awaitClose { activeCall.get()?.cancel() }
    }.buffer(Channel.UNLIMITED)

    // ---- Test connection ----

    private fun testOpenAi(profile: ProviderProfile): String {
        val bodyFor = { field: String ->
            openAiBody(
                profile = profile,
                system = null,
                user = "Reply with the single word OK.",
                maxTokens = 32,
                stream = false,
                maxTokensField = field
            )
        }
        var response = execute(buildOpenAiRequest(profile, bodyFor("max_tokens")))
        if (!response.isSuccessful && response.code == 400) {
            val bodyText = response.body?.string().orEmpty()
            response.close()
            if (bodyText.contains("max_tokens", ignoreCase = true)) {
                response = execute(buildOpenAiRequest(profile, bodyFor("max_completion_tokens")))
            } else {
                throw AiException(httpErrorMessage(profile, 400, bodyText))
            }
        }
        response.use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw AiException(httpErrorMessage(profile, resp.code, bodyText))
            val json = try {
                JSONObject(bodyText)
            } catch (_: Exception) {
                throw AiException("The provider returned a 200 response that was not valid JSON.")
            }
            val content = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.opt("content")
            val text = (content as? String)?.trim().orEmpty()
            if (text.isEmpty()) {
                throw AiException("The provider answered, but returned no text. Check that this model supports chat completions.")
            }
            return snippet(text)
        }
    }

    private fun testAnthropic(profile: ProviderProfile): String {
        val body = JSONObject()
            .put("model", profile.model.trim())
            .put("max_tokens", 32)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", "Reply with the single word OK.")
                )
            )
            .toString()
        val request = Request.Builder()
            .url(ANTHROPIC_URL)
            .header("x-api-key", profile.apiKey.orEmpty())
            .header("anthropic-version", ANTHROPIC_VERSION)
            .post(body.toRequestBody(jsonMediaType))
            .build()
        execute(request).use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw AiException(httpErrorMessage(profile, resp.code, bodyText))
            val json = try {
                JSONObject(bodyText)
            } catch (_: Exception) {
                throw AiException("The provider returned a 200 response that was not valid JSON.")
            }
            val content = json.optJSONArray("content")
            val parts = mutableListOf<String>()
            if (content != null) {
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i) ?: continue
                    val text = part.opt("text")
                    if (part.opt("type") == "text" && text is String && text.isNotBlank()) parts += text.trim()
                }
            }
            val text = parts.joinToString(" ").trim()
            if (text.isEmpty()) {
                throw AiException("Anthropic answered, but returned no text. Check that this model supports text output.")
            }
            return snippet(text)
        }
    }

    private fun testGemini(profile: ProviderProfile): String {
        val model = geminiModel(profile.model)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent"
            .toHttpUrlOrNull()
            ?: throw AiException("The Gemini model name is not valid. Use a name like gemini-2.5-flash.")
        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "role", "user"
                    ).put("parts", JSONArray().put(JSONObject().put("text", "Reply with the single word OK.")))
                )
            )
            .put("generationConfig", JSONObject().put("maxOutputTokens", 32))
            .toString()
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", profile.apiKey.orEmpty())
            .post(body.toRequestBody(jsonMediaType))
            .build()
        execute(request).use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw AiException(httpErrorMessage(profile, resp.code, bodyText))
            val json = try {
                JSONObject(bodyText)
            } catch (_: Exception) {
                throw AiException("The provider returned a 200 response that was not valid JSON.")
            }
            val blockReason = json.optJSONObject("promptFeedback")?.opt("blockReason") as? String
            if (!blockReason.isNullOrBlank()) {
                throw AiException("Gemini blocked the test prompt ($blockReason).")
            }
            val candidate = json.optJSONArray("candidates")?.optJSONObject(0)
            val parts = candidate?.optJSONObject("content")?.optJSONArray("parts")
            val texts = mutableListOf<String>()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val thought = part.opt("thought")
                    if (thought is Boolean && thought) continue
                    val text = part.opt("text")
                    if (text is String && text.isNotBlank()) texts += text.trim()
                }
            }
            val text = texts.joinToString(" ").trim()
            if (text.isEmpty()) {
                throw AiException("Gemini answered, but returned no text. Check that this model supports text output.")
            }
            return snippet(text)
        }
    }

    // ---- Requests ----

    private fun buildStreamRequest(
        profile: ProviderProfile,
        system: String,
        user: String,
        maxTokens: Int,
        useCompletionTokens: Boolean
    ): Request = when (profile.type) {
        ProviderType.OPENAI -> buildOpenAiRequest(
            profile,
            openAiBody(
                profile = profile,
                system = system,
                user = user,
                maxTokens = maxTokens,
                stream = true,
                maxTokensField = if (useCompletionTokens) "max_completion_tokens" else "max_tokens"
            )
        )

        ProviderType.ANTHROPIC -> {
            val messages = JSONArray().put(JSONObject().put("role", "user").put("content", user))
            val body = JSONObject()
                .put("model", profile.model.trim())
                .put("max_tokens", maxTokens)
                .put("system", system)
                .put("messages", messages)
                .put("stream", true)
                .toString()
            Request.Builder()
                .url(ANTHROPIC_URL)
                .header("x-api-key", profile.apiKey.orEmpty())
                .header("anthropic-version", ANTHROPIC_VERSION)
                .post(body.toRequestBody(jsonMediaType))
                .build()
        }

        ProviderType.GEMINI -> {
            val model = geminiModel(profile.model)
            val url = "https://generativelanguage.googleapis.com/v1beta/models/${model}:streamGenerateContent?alt=sse"
                .toHttpUrlOrNull()
                ?: throw AiException("The Gemini model name is not valid. Use a name like gemini-2.5-flash.")
            val body = JSONObject()
                .put(
                    "system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))
                )
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", user)))
                    )
                )
                .put(
                    "generationConfig",
                    JSONObject().put("maxOutputTokens", maxTokens)
                )
                .toString()
            Request.Builder()
                .url(url)
                .header("x-goog-api-key", profile.apiKey.orEmpty())
                .post(body.toRequestBody(jsonMediaType))
                .build()
        }
    }

    private fun openAiBody(
        profile: ProviderProfile,
        system: String?,
        user: String,
        maxTokens: Int,
        stream: Boolean,
        maxTokensField: String
    ): String {
        val messages = JSONArray()
        if (system != null) messages.put(JSONObject().put("role", "system").put("content", system))
        messages.put(JSONObject().put("role", "user").put("content", user))
        return JSONObject()
            .put("model", profile.model.trim())
            .put("messages", messages)
            .put("stream", stream)
            .put(maxTokensField, maxTokens)
            .toString()
    }

    private fun buildOpenAiRequest(profile: ProviderProfile, body: String): Request {
        val base = when (val checked = ProviderValidator.validateBaseUrl(profile.baseUrl, profile.allowLocalHttp)) {
            is UrlResult.Invalid -> throw AiException(checked.message)
            is UrlResult.Valid -> checked.normalizedBaseUrl
        }
        val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val builder = Request.Builder()
            .url(endpoint)
            .post(body.toRequestBody(jsonMediaType))
        if (!profile.apiKey.isNullOrBlank()) builder.header("Authorization", "Bearer ${profile.apiKey.trim()}")
        return builder.build()
    }

    private fun geminiModel(raw: String): String {
        val model = raw.trim().removePrefix("models/")
        if (model.isBlank() || !model.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' }) {
            throw AiException("The Gemini model name is not valid. Use a name like gemini-2.5-flash.")
        }
        return model
    }

    private fun execute(request: Request): Response = try {
        http.newCall(request).execute()
    } catch (e: IOException) {
        throw e
    }

    // ---- Error text (plain English, never includes a key) ----

    private fun httpErrorMessage(profile: ProviderProfile, code: Int, body: String): String {
        val detail = extractProviderError(body)?.let { redact(it, profile.apiKey) }?.take(260)
        val base = when (code) {
            401, 403 -> "${profile.type.label} authentication failed. Check the API key and whether this model is allowed for it."
            402 -> "${profile.type.label} says the account has no credit (HTTP 402)."
            404 -> "${profile.type.label} could not find that URL or model (HTTP 404). Check the base URL and model name."
            429 -> "${profile.type.label} is rate-limiting requests or the account is out of quota (HTTP 429). Try again later."
            in 500..599 -> "${profile.type.label} had a server error (HTTP $code). Try again later."
            else -> "${profile.type.label} rejected the request (HTTP $code)."
        }
        return if (detail.isNullOrBlank()) base else "$base $detail"
    }

    private fun extractProviderError(body: String): String? {
        if (body.isBlank()) return null
        return try {
            val json = JSONObject(body)
            val error = json.opt("error")
            val message = when (error) {
                is JSONObject -> (error.opt("message") as? String) ?: (error.opt("type") as? String)
                is String -> error
                else -> null
            }
            val fallback = (json.opt("message") as? String) ?: (json.opt("detail") as? String)
            (message ?: fallback)?.trim()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotEmpty() }
                ?: body.trim().replace(Regex("\\s+"), " ").take(200).takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            body.trim().replace(Regex("\\s+"), " ").take(200).takeIf { it.isNotEmpty() }
        }
    }

    private fun redact(text: String, key: String?): String {
        if (key.isNullOrBlank()) return text
        return text.replace(key.trim(), "[key]")
    }

    private fun networkMessage(profile: ProviderProfile, error: IOException): String {
        val host = try {
            when (profile.type) {
                ProviderType.OPENAI -> profile.baseUrl.toHttpUrlOrNull()?.host
                ProviderType.ANTHROPIC -> "api.anthropic.com"
                ProviderType.GEMINI -> "generativelanguage.googleapis.com"
            }
        } catch (_: Exception) {
            null
        } ?: "the provider"
        val cleanedHost = redact(host, profile.apiKey)
        return when (error) {
            is UnknownHostException -> "Could not find $cleanedHost. Check the URL and your internet connection."
            is SocketTimeoutException -> "The provider did not answer in time. Try again."
            is SSLException -> "Could not make a secure HTTPS connection to $cleanedHost."
            is ConnectException -> "Could not connect to $cleanedHost. Check the URL and that the server is running."
            else -> {
                val detail = error.message?.let { redact(it, profile.apiKey) }?.take(160)
                if (detail.isNullOrBlank()) {
                    "Network error while talking to $cleanedHost."
                } else {
                    "Network error while talking to $cleanedHost: $detail"
                }
            }
        }
    }

    private fun snippet(text: String): String =
        text.replace(Regex("\\s+"), " ").trim().take(80)

    companion object {
        const val ANTHROPIC_URL = "https://api.anthropic.com/v1/messages"
        const val ANTHROPIC_VERSION = "2023-06-01"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
