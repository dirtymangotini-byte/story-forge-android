package com.mangotini.storyforge

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * API 36 emulator journey with no real keys or network. A MockWebServer on the
 * device answers as an OpenAI-compatible provider on 127.0.0.1.
 */
@RunWith(AndroidJUnit4::class)
class StoryForgeJourneyTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var server: MockWebServer
    private val requestCount = AtomicInteger(0)

    @Before
    fun setUp() {
        requestCount.set(0)
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requestCount.incrementAndGet()
                if (request.path != "/v1/chat/completions") {
                    return MockResponse().setResponseCode(404)
                        .setBody("{\"error\":{\"message\":\"Not found\"}}")
                }
                val body = request.body.readUtf8()
                return when {
                    body.contains("Reply with the single word OK.") -> jsonOk("OK")
                    body.contains("fresh new full draft") -> sseResponse(regenerateBody)
                    body.contains("Write chapter 1 from the start") -> slowStreamResponse()
                    else -> MockResponse().setResponseCode(400)
                        .setBody("{\"error\":{\"message\":\"Unexpected request in emulator test.\"}}")
                }
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        try {
            server.shutdown()
        } catch (_: Exception) {
            // The throttled stream may close abruptly after the user taps Stop.
        }
    }

    private fun jsonOk(content: String): MockResponse = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(
            "{\"id\":\"test\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"$content\"},\"finish_reason\":\"stop\"}]}"
        )

    private fun sseResponse(body: String): MockResponse = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "text/event-stream")
        .setHeader("Cache-Control", "no-cache")
        .setBody(Buffer().write(body.toByteArray()))

    private fun slowStreamResponse(): MockResponse {
        val firstLine = "data: {\"id\":\"test\",\"choices\":[{\"delta\":{\"content\":\"The forge fire woke Mira.\"},\"finish_reason\":null}]}\n\n"
        val follow = "data: {\"id\":\"test\",\"choices\":[{\"delta\":{\"content\":\" She crossed the yard toward the old bell tower.\"},\"finish_reason\":null}]}\n\n"
        val body = buildString {
            append(firstLine)
            repeat(80) { append(follow) }
        }
        return sseResponse(body).throttleBody(512, 300, TimeUnit.MILLISECONDS)
    }

    private val regenerateBody = buildString {
        append("data: {\"id\":\"test\",\"choices\":[{\"delta\":{\"content\":\"A new dawn broke over the forge.\"},\"finish_reason\":null}]}\n\n")
        append("data: {\"id\":\"test\",\"choices\":[{\"delta\":{\"content\":\" Mira lit the coals.\"},\"finish_reason\":null}]}\n\n")
        append("data: {\"id\":\"test\",\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n")
        append("data: [DONE]\n\n")
    }

    private fun waitForText(fragment: String, timeoutMillis: Long = 15_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(fragment, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTag(tag: String, timeoutMillis: Long = 15_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTagGone(tag: String, timeoutMillis: Long = 15_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun waitForEditorText(fragment: String, timeoutMillis: Long = 15_000) {
        composeRule.waitUntil(timeoutMillis) {
            try {
                composeRule.onNodeWithTag("chapter_editor").assertTextContains(fragment, substring = true)
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    private fun waitUntilEnabled(tag: String, timeoutMillis: Long = 15_000) {
        composeRule.waitUntil(timeoutMillis) {
            try {
                composeRule.onNodeWithTag(tag).assertIsEnabled()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    @Test
    fun journey_providerStoryGenerateStopRegenerateManualEditExportAndRestore() {
        // 1. Fresh home screen shows no provider and the new-story entry point.
        waitForText("Story Forge")
        waitForText("No AI provider set")
        composeRule.onNodeWithTag("home_settings").performClick()

        // 2. Add a fake OpenAI-compatible local provider.
        waitForTag("settings_base_url")
        val baseUrl = "http://127.0.0.1:${server.port}/v1"
        composeRule.onNodeWithTag("settings_base_url").performScrollTo().performTextReplacement(baseUrl)
        composeRule.onNodeWithTag("settings_model").performScrollTo().performTextReplacement("test-model")
        composeRule.onNodeWithTag("settings_api_key").performScrollTo().performTextReplacement("sk-test-key-not-real")
        composeRule.onNodeWithTag("settings_allow_local_http").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_save_test").performScrollTo().performClick()
        waitForText("Connection OK", 20_000)
        composeRule.onNodeWithTag("settings_use_provider").performScrollTo().performClick()
        waitForText("Active provider: OpenAI-compatible", 15_000)
        waitForText("Writing with OpenAI-compatible", 15_000)

        // 3. Back home, open the 4-step wizard and create a 2-chapter story.
        composeRule.onNodeWithTag("back_button").performClick()
        waitForTag("home_new_story")
        composeRule.onNodeWithTag("home_new_story").performClick()
        waitForTag("wizard_title")
        composeRule.onNodeWithTag("wizard_title").performScrollTo().performTextReplacement("The Bell Below")
        composeRule.onNodeWithTag("wizard_premise").performScrollTo()
            .performTextReplacement("A drowned bell rings under the reservoir, and only Mira hears it.")
        composeRule.onNodeWithTag("wizard_next").performClick()
        waitForTag("wizard_target_chapters")
        composeRule.onNodeWithTag("wizard_target_chapters").performScrollTo().performTextReplacement("2")
        composeRule.onNodeWithTag("wizard_next").performClick()
        waitForTag("wizard_ai_arcs")
        composeRule.onNodeWithTag("wizard_next").performClick()
        waitForTag("wizard_create")
        composeRule.onNodeWithTag("wizard_create").performClick()
        waitForText("The Bell Below", 15_000)
        waitForText("Overview")

        // 4. Open Chapter 1; blank purpose blocks Generate.
        composeRule.onNodeWithTag("tab_chapters").performClick()
        waitForTag("open_chapter_1")
        composeRule.onNodeWithTag("open_chapter_1").performClick()
        waitForTag("chapter_edit_target")
        waitForTag("chapter_purpose_warning")
        composeRule.onNodeWithTag("chapter_generate").assertIsNotEnabled()

        // 5. Set the chapter purpose; Generate unlocks.
        composeRule.onNodeWithTag("chapter_edit_target").performClick()
        waitForTag("target_purpose")
        composeRule.onNodeWithTag("target_purpose").performTextReplacement(
            "Mira hears the bell under the reservoir and decides to investigate the locked tower."
        )
        composeRule.onNodeWithTag("target_title").performScrollTo().performTextReplacement("The Drowned Bell")
        composeRule.onNodeWithTag("target_save").performClick()
        waitForTagGone("chapter_purpose_warning")
        waitUntilEnabled("chapter_generate")

        // 6. Stream and Stop: the partial draft becomes version 1.
        composeRule.onNodeWithTag("chapter_generate").performClick()
        waitForEditorText("The forge fire woke Mira.", 15_000)
        waitForTag("chapter_stop")
        composeRule.onNodeWithTag("chapter_stop").performClick()
        waitForText("Stopped. The partial draft was saved as version 1.", 15_000)
        waitForTag("chapter_regenerate")

        // 7. Regenerate: version 2 is saved and version 1 is still listed.
        composeRule.onNodeWithTag("chapter_regenerate").performClick()
        waitForEditorText("A new dawn broke over the forge.", 15_000)
        waitForText("Fresh draft saved as version 2.", 15_000)
        composeRule.onNodeWithTag("chapter_versions_button").performClick()
        waitForTag("version_item_1")
        waitForTag("version_item_2")
        composeRule.onNodeWithText("Close").performClick()
        waitForTagGone("version_item_1")

        // 8. Manual edit and Save version: version 3.
        composeRule.onNodeWithTag("chapter_editor").performTextReplacement(
            "A new dawn broke over the forge. Mira lit the coals. She smiled."
        )
        composeRule.onNodeWithTag("chapter_save_version").performClick()
        waitForText("Saved as version 3.", 15_000)

        // 9. Versions list keeps version 1, 2, and 3.
        composeRule.onNodeWithTag("chapter_versions_button").performClick()
        waitForTag("version_item_1")
        waitForTag("version_item_2")
        waitForTag("version_item_3")
        composeRule.onNodeWithText("Close").performClick()
        waitForTagGone("version_item_3")

        // 10. Export Markdown preview shows the chapter.
        composeRule.onNodeWithTag("chapter_export_button").performClick()
        waitForText("Export Markdown")
        waitForText("# The Bell Below", 10_000)
        waitForText("## Chapter 1: The Drowned Bell", 10_000)
        waitForText("She smiled.", 10_000)
        composeRule.onNodeWithText("Close").performClick()
        waitForTagGone("export_preview")

        // 11. Restore version 1: adds version 4 and keeps version 1.
        composeRule.onNodeWithTag("chapter_versions_button").performClick()
        waitForTag("restore_version_1")
        composeRule.onNodeWithTag("restore_version_1").performScrollTo().performClick()
        waitForText("Restored version 1 as new version 4.", 15_000)
        waitForEditorText("The forge fire woke Mira.", 15_000)
        composeRule.onNodeWithTag("chapter_versions_button").performClick()
        waitForTag("version_item_1")
        waitForTag("version_item_4")
        composeRule.onNodeWithText("Close").performClick()

        // Only the connection test and two streaming calls should have reached the provider.
        assertTrue("Expected 3 provider requests, got ${requestCount.get()}", requestCount.get() == 3)
    }
}
