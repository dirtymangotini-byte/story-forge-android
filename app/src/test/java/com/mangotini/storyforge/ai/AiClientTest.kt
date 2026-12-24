package com.mangotini.storyforge.ai

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class AiClientTest {

    private fun client(): AiClient = AiClient(
        OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(2, TimeUnit.SECONDS)
            .build()
    )

    private fun openAiProfile(server: MockWebServer, key: String? = "sk-test-secret") = ProviderProfile(
        type = ProviderType.OPENAI,
        baseUrl = server.url("/v1").toString().trimEnd('/'),
        model = "test-model",
        apiKey = key,
        contextBudget = 4096,
        allowLocalHttp = true
    )

    @Test
    fun streamsOpenAiSseAndSendsExpectedRequest() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"content\":\"Hello \"},\"finish_reason\":null}]}\n\n" +
                        "data: {\"choices\":[{\"delta\":{\"content\":\"forge\"},\"finish_reason\":\"stop\"}]}\n\n" +
                        "data: [DONE]\n\n"
                )
        )
        server.start()
        try {
            val chunks = client().stream(openAiProfile(server), "system text", "user text", 123).toList()
            val text = chunks.filterIsInstance<StreamChunk.Text>().joinToString("") { it.text }
            assertEquals("Hello forge", text)
            assertTrue(chunks.any { it is StreamChunk.Finished && !it.truncated })

            val recorded = server.takeRequest()
            assertEquals("/v1/chat/completions", recorded.path)
            assertEquals("Bearer sk-test-secret", recorded.getHeader("Authorization"))
            val body = recorded.body.readUtf8()
            assertTrue(body.contains("\"model\":\"test-model\""))
            assertTrue(body.contains("\"stream\":true"))
            assertTrue(body.contains("\"max_tokens\":123"))
            assertTrue(body.contains("system text"))
            assertTrue(body.contains("user text"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun retriesWithMaxCompletionTokensOnOpenAiStyleError() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("{\"error\":{\"message\":\"Unsupported parameter: 'max_tokens' is not supported with this model. Use 'max_completion_tokens' instead.\"}}")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data: {\"choices\":[{\"delta\":{\"content\":\"OK\"}}]}\n\ndata: [DONE]\n\n")
        )
        server.start()
        try {
            val chunks = client().stream(openAiProfile(server), "sys", "user", 50).toList()
            assertEquals("OK", chunks.filterIsInstance<StreamChunk.Text>().joinToString("") { it.text })
            val first = server.takeRequest().body.readUtf8()
            val second = server.takeRequest().body.readUtf8()
            assertTrue(first.contains("\"max_tokens\":50"))
            assertTrue(second.contains("\"max_completion_tokens\":50"))
            assertFalse(second.contains("\"max_tokens\""))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun testConnectionWorksForOpenAiCompatible() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"OK\"}}]}")
        )
        server.start()
        try {
            val answer = client().testConnection(openAiProfile(server))
            assertEquals("OK", answer)
            val recorded = server.takeRequest()
            assertEquals("/v1/chat/completions", recorded.path)
            assertTrue(recorded.body.readUtf8().contains("\"stream\":false"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun authErrorIsPlainAndNeverEchoesTheKey() = runBlocking {
        val server = MockWebServer()
        val key = "sk-super-secret-value"
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("{\"error\":{\"message\":\"Incorrect API key provided: $key\"}}")
        )
        server.start()
        var failure: Throwable? = null
        try {
            try {
                client().testConnection(openAiProfile(server, key))
            } catch (e: Exception) {
                failure = e
            }
        } finally {
            server.shutdown()
        }
        assertTrue(failure is AiException)
        val message = failure!!.message.orEmpty()
        assertTrue(message.contains("authentication failed"))
        assertFalse("Error must not contain the API key", message.contains(key))
        assertTrue(message.contains("[key]"))
    }

    @Test
    fun networkErrorNamesHostAndIsPlain() = runBlocking {
        val server = MockWebServer()
        server.start()
        val base = server.url("/v1").toString().trimEnd('/')
        server.shutdown()
        val profile = ProviderProfile(ProviderType.OPENAI, base, "m", "k", 4096, true)
        var failure: Throwable? = null
        try {
            client().testConnection(profile)
        } catch (e: Exception) {
            failure = e
        }
        assertTrue(failure is AiException)
        assertTrue(failure!!.message!!.contains("localhost"))
    }
}
