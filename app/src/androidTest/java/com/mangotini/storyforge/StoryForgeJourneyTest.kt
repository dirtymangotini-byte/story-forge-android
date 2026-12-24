package com.mangotini.storyforge

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * API 36 emulator journey with no real keys or network. A MockWebServer on the
 * device answers as an OpenAI-compatible provider on 127.0.0.1, serves the mock
 * GitHub Releases list for the updater, and serves the app's own debug APK as the
 * downloaded update file.
 */
@RunWith(AndroidJUnit4::class)
class StoryForgeJourneyTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var server: MockWebServer
    private val requestCount = AtomicInteger(0)
    private val releaseRequests = AtomicInteger(0)
    private val updateApkRequests = AtomicInteger(0)
    private val providerBodies = java.util.Collections.synchronizedList(mutableListOf<String>())
    private lateinit var baseUrl: String
    private lateinit var apkBytes: ByteArray

    @Before
    fun setUp() {
        requestCount.set(0)
        releaseRequests.set(0)
        updateApkRequests.set(0)
        providerBodies.clear()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/v1/chat/completions" -> {
                        requestCount.incrementAndGet()
                        val body = request.body.readUtf8()
                        providerBodies += body
                        when {
                            body.contains("Reply with the single word OK.") -> jsonOk("OK")
                            body.contains("fresh new full draft") -> sseResponse(regenerateBody)
                            body.contains("Write chapter 1 from the start") -> slowStreamResponse()
                            else -> MockResponse().setResponseCode(400)
                                .setBody("{\"error\":{\"message\":\"Unexpected request in emulator test.\"}}")
                        }
                    }
                    path.startsWith("/repos/dirtymangotini-byte/story-forge-android/releases") -> {
                        releaseRequests.incrementAndGet()
                        MockResponse().setResponseCode(200)
                            .setHeader("Content-Type", "application/json")
                            .setBody(releaseJson())
                    }
                    path == "/download/story-forge-0.4.0-debug.apk" -> {
                        updateApkRequests.incrementAndGet()
                        MockResponse().setResponseCode(200)
                            .setHeader("Content-Type", "application/octet-stream")
                            .setBody(Buffer().write(apkBytes))
                    }
                    else -> MockResponse().setResponseCode(404)
                        .setBody("{\"error\":{\"message\":\"Not found\"}}")
                }
            }
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.port}"
        val app = composeRule.activity.application as StoryForgeApp
        app.container.updateApiBaseUrl = baseUrl
        apkBytes = File(app.applicationInfo.sourceDir).readBytes()
    }

    @After
    fun tearDown() {
        try {
            server.shutdown()
        } catch (_: Exception) {
            // The throttled stream may close abruptly after the user taps Stop.
        }
    }

    private fun releaseJson(): String = """
        [
          {
            "tag_name": "v0.4.0",
            "html_url": "$baseUrl/releases/v0.4.0",
            "body": "Version 0.4.0 · build 4\n\nTest release notes for the journey.",
            "assets": [
              {
                "name": "story-forge-0.4.0-debug.apk",
                "browser_download_url": "$baseUrl/download/story-forge-0.4.0-debug.apk"
              }
            ]
          }
        ]
    """.trimIndent()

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

    private fun waitForTagText(tag: String, fragment: String, timeoutMillis: Long = 15_000) {
        composeRule.waitUntil(timeoutMillis) {
            try {
                composeRule.onNodeWithTag(tag).assertTextContains(fragment, substring = true)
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

    /** Scrolls a lazy list until the item with [itemTag] is composed. */
    private fun scrollToTag(listTag: String, itemTag: String) {
        composeRule.onNodeWithTag(listTag).performScrollToNode(hasTestTag(itemTag))
    }

    @Test
    fun journey_updaterStoryGenerateStopRegenerateBeatSheetContinuityExportAndRestore() {
        // 1. Fresh home screen shows no provider and the new-story entry point.
        waitForText("Story Forge")
        waitForText("No AI provider set")
        composeRule.onNodeWithTag("home_settings").performClick()

        // 2. Add a fake OpenAI-compatible local provider.
        waitForTag("settings_base_url")
        val providerUrl = "http://127.0.0.1:${server.port}/v1"
        composeRule.onNodeWithTag("settings_base_url").performScrollTo().performTextReplacement(providerUrl)
        composeRule.onNodeWithTag("settings_model").performScrollTo().performTextReplacement("test-model")
        composeRule.onNodeWithTag("settings_api_key").performScrollTo().performTextReplacement("sk-test-key-not-real")
        composeRule.onNodeWithTag("settings_allow_local_http").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_save_test").performScrollTo().performClick()
        waitForText("Connection OK", 20_000)
        composeRule.onNodeWithTag("settings_use_provider").performScrollTo().performClick()
        waitForText("Active provider: OpenAI-compatible", 15_000)
        waitForText("Writing with OpenAI-compatible", 15_000)

        // 2a. What's new: the offline screen lists every version newest first, marks the
        // current build's version, and goes back to 0.2.0 and 0.1.0.
        composeRule.onNodeWithTag("settings_whats_new").performScrollTo().performClick()
        waitForTag("whats_new_list")
        waitForText("What's new")
        waitForTagText("whats_new_version_0", "0.3.0")
        waitForTagText("whats_new_version_0", "Current version")
        scrollToTag("whats_new_list", "whats_new_version_1")
        waitForTagText("whats_new_version_1", "0.2.0")
        scrollToTag("whats_new_list", "whats_new_version_2")
        waitForTagText("whats_new_version_2", "0.1.0")
        composeRule.onNodeWithTag("back_button").performClick()
        waitForTag("settings_whats_new")

        // 2b. App updates: installed version and build are shown, a manual check reads the
        // mock release list, shows the new version and notes, then downloads and verifies
        // the APK served by the mock server (the app's own debug APK).
        composeRule.onNodeWithTag("settings_installed_version").performScrollTo()
        waitForTagText("settings_installed_version", "version 0.3.0")
        waitForTagText("settings_installed_version", "build 3")
        composeRule.onNodeWithTag("settings_check_updates").performScrollTo().performClick()
        waitForText("Version 0.4.0 (build 4) is available", 20_000)
        waitForText("Test release notes for the journey.", 10_000)
        composeRule.onNodeWithTag("settings_update_action").performScrollTo().performClick()
        waitForText("Update downloaded. Tap Install update to open the Android installer.", 30_000)
        assertTrue("Expected at least one update check", releaseRequests.get() >= 1)
        assertEquals("Expected one APK download", 1, updateApkRequests.get())

        // 3. Back home: the update card is shown, then open the 4-step wizard and create a
        // 2-chapter story with the default Three-Act structure.
        composeRule.onNodeWithTag("back_button").performClick()
        waitForTag("home_update_banner")
        waitForText("Update available")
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

        // 3b. Add one story bible continuity note so the continuity check can list it.
        composeRule.onNodeWithTag("tab_bible").performClick()
        waitForTag("bible_list")
        scrollToTag("bible_list", "add_continuity")
        composeRule.onNodeWithTag("add_continuity").performClick()
        waitForTag("continuity_text")
        composeRule.onNodeWithTag("continuity_text").performTextReplacement("Mira carries her father's key.")
        composeRule.onNodeWithTag("continuity_save").performClick()
        waitForText("Mira carries her father's key.", 10_000)

        // 3c. Beat sheet: change the template to Seven-Point, rename a beat, move it down,
        // skip a beat, and map the renamed beat to Chapter 2.
        composeRule.onNodeWithTag("tab_overview").performClick()
        waitForTag("overview_list")
        scrollToTag("overview_list", "open_beat_sheet")
        composeRule.onNodeWithTag("open_beat_sheet").performClick()
        waitForTag("beat_sheet_list")
        waitForText("Three-Act")
        composeRule.onNodeWithTag("beat_change_template").performScrollTo().performClick()
        waitForTag("template_seven_point")
        composeRule.onNodeWithTag("template_seven_point").performScrollTo().performClick()
        waitForTag("confirm_replace_beats")
        composeRule.onNodeWithTag("confirm_replace_beats").performClick()
        waitForText("7 beats · 0 mapped to chapters", 10_000)
        waitForText("Seven-Point", 10_000)

        scrollToTag("beat_sheet_list", "beat_edit_0")
        composeRule.onNodeWithTag("beat_edit_0").performClick()
        waitForTag("beat_title_input")
        composeRule.onNodeWithTag("beat_title_input").performTextReplacement("Custom Hook")
        composeRule.onNodeWithTag("beat_save").performClick()
        waitForText("Custom Hook", 10_000)

        scrollToTag("beat_sheet_list", "beat_down_0")
        composeRule.onNodeWithTag("beat_down_0").performClick()
        scrollToTag("beat_sheet_list", "beat_title_0")
        waitForTagText("beat_title_0", "Plot Turn 1")
        scrollToTag("beat_sheet_list", "beat_title_1")
        waitForTagText("beat_title_1", "Custom Hook")

        scrollToTag("beat_sheet_list", "beat_skip_2")
        composeRule.onNodeWithTag("beat_skip_2").performClick()
        waitForTag("beat_skipped_2")

        scrollToTag("beat_sheet_list", "beat_assign_1")
        composeRule.onNodeWithTag("beat_assign_1").performClick()
        waitForTag("beat_chapter_2")
        composeRule.onNodeWithTag("beat_chapter_2").performScrollTo().performClick()
        waitForTag("beat_chapter_chip_1")

        composeRule.onNodeWithTag("back_button").performClick()

        // 3d. Scene and sequel planner: add a plan for Chapter 1 with all six template parts.
        waitForTag("overview_list")
        scrollToTag("overview_list", "open_scene_sequel")
        composeRule.onNodeWithTag("open_scene_sequel").performClick()
        waitForTag("scene_sequel_list")
        waitForTagText("scene_empty", "No scene and sequel plans yet")
        composeRule.onNodeWithTag("scene_add").performScrollTo().performClick()
        waitForTag("scene_goal_input")
        composeRule.onNodeWithTag("scene_chapter_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("scene_title_input").performScrollTo().performTextReplacement("The locked tower")
        composeRule.onNodeWithTag("scene_goal_input").performScrollTo().performTextReplacement("Reach the bell rope")
        composeRule.onNodeWithTag("scene_conflict_input").performScrollTo().performTextReplacement("The stairs crumble")
        composeRule.onNodeWithTag("scene_setback_input").performScrollTo().performTextReplacement("The rope snaps")
        composeRule.onNodeWithTag("sequel_reaction_input").performScrollTo().performTextReplacement("Mira freezes")
        composeRule.onNodeWithTag("sequel_dilemma_input").performScrollTo().performTextReplacement("Climb without rope or retreat")
        composeRule.onNodeWithTag("sequel_decision_input").performScrollTo().performTextReplacement("She searches for another way up")
        composeRule.onNodeWithTag("scene_save").performClick()
        waitForTag("scene_card_0")
        waitForTagText("scene_card_0", "The locked tower")
        waitForTagText("scene_card_0", "Reach the bell rope")
        waitForTagText("scene_card_0", "She searches for another way up")
        composeRule.onNodeWithTag("back_button").performClick()

        // 3e. Try-fail cycles: one goal with two fails then a win (no warning), and one goal
        // won on the first try (flagged as won too easily).
        waitForTag("overview_list")
        scrollToTag("overview_list", "open_try_fail")
        composeRule.onNodeWithTag("open_try_fail").performClick()
        waitForTag("tryfail_list")
        waitForTagText("tryfail_empty", "Nothing found")
        composeRule.onNodeWithTag("tryfail_add_goal").performClick()
        waitForTag("tryfail_goal_input")
        composeRule.onNodeWithTag("tryfail_goal_input").performTextReplacement("Find the silver key")
        composeRule.onNodeWithTag("tryfail_goal_save").performClick()
        waitForTag("tryfail_goal_0")
        waitForTagText("tryfail_summary_0", "No tries yet")
        composeRule.onNodeWithTag("tryfail_attempt_add_0").performClick()
        waitForTag("attempt_text")
        composeRule.onNodeWithTag("attempt_text").performTextReplacement("Ask the ferryman")
        composeRule.onNodeWithTag("attempt_outcome_fail").performScrollTo().performClick()
        composeRule.onNodeWithTag("attempt_chapter_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("attempt_save").performClick()
        waitForTag("tryfail_attempt_0_0")
        scrollToTag("tryfail_list", "tryfail_attempt_add_0")
        composeRule.onNodeWithTag("tryfail_attempt_add_0").performClick()
        waitForTag("attempt_text")
        composeRule.onNodeWithTag("attempt_text").performTextReplacement("Search the tower")
        composeRule.onNodeWithTag("attempt_outcome_fail").performScrollTo().performClick()
        composeRule.onNodeWithTag("attempt_save").performClick()
        waitForTag("tryfail_attempt_0_1")
        scrollToTag("tryfail_list", "tryfail_attempt_add_0")
        composeRule.onNodeWithTag("tryfail_attempt_add_0").performClick()
        waitForTag("attempt_text")
        composeRule.onNodeWithTag("attempt_text").performTextReplacement("Trade the watch")
        composeRule.onNodeWithTag("attempt_outcome_win").performScrollTo().performClick()
        composeRule.onNodeWithTag("attempt_save").performClick()
        waitForTag("tryfail_attempt_0_2")
        waitForTagText("tryfail_summary_0", "2 fails before the win")
        assertTrue(
            "A goal with two fails before the win must not be flagged",
            composeRule.onAllNodesWithTag("tryfail_too_easy_0").fetchSemanticsNodes().isEmpty()
        )
        scrollToTag("tryfail_list", "tryfail_add_goal")
        composeRule.onNodeWithTag("tryfail_add_goal").performClick()
        waitForTag("tryfail_goal_input")
        composeRule.onNodeWithTag("tryfail_goal_input").performTextReplacement("Open the gate")
        composeRule.onNodeWithTag("tryfail_goal_save").performClick()
        scrollToTag("tryfail_list", "tryfail_goal_1")
        waitForTag("tryfail_goal_1")
        scrollToTag("tryfail_list", "tryfail_attempt_add_1")
        composeRule.onNodeWithTag("tryfail_attempt_add_1").performClick()
        waitForTag("attempt_text")
        composeRule.onNodeWithTag("attempt_text").performTextReplacement("Push the gate")
        composeRule.onNodeWithTag("attempt_outcome_win").performScrollTo().performClick()
        composeRule.onNodeWithTag("attempt_save").performClick()
        waitForTag("tryfail_attempt_1_0")
        waitForTag("tryfail_too_easy_1")
        waitForTagText("tryfail_too_easy_1", "Won too easily")
        waitForTagText("tryfail_summary_1", "0 fails before the win")
        composeRule.onNodeWithTag("back_button").performClick()

        // 3f. Promise and payoff register: add an unpaid promise set up in Chapter 1.
        waitForTag("overview_list")
        scrollToTag("overview_list", "open_promises")
        composeRule.onNodeWithTag("open_promises").performClick()
        waitForTag("promises_list")
        waitForTagText("promise_empty", "Nothing found")
        composeRule.onNodeWithTag("promise_add").performClick()
        waitForTag("promise_text")
        composeRule.onNodeWithTag("promise_text").performTextReplacement("I will find the silver key.")
        composeRule.onNodeWithTag("promise_setup_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("promise_payoff_none").performScrollTo().performClick()
        composeRule.onNodeWithTag("promise_save").performClick()
        waitForTag("promise_card_0")
        waitForTagText("promise_card_0", "Set up in Chapter 1")
        waitForTagText("promise_card_0", "Not tied to a payoff chapter yet")
        composeRule.onNodeWithTag("back_button").performClick()

        // 4. Chapters tab shows the beat mapped to Chapter 2. Open Chapter 1; blank purpose
        // with no mapped beat blocks Generate.
        waitForTag("overview_list")
        composeRule.onNodeWithTag("tab_chapters").performClick()
        waitForTag("chapters_list")
        scrollToTag("chapters_list", "chapter_beat_2")
        waitForTagText("chapter_beat_2", "Beat: Custom Hook")
        scrollToTag("chapters_list", "open_chapter_1")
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

        // 8. Manual edit with a promise sentence, then Save version: version 3.
        composeRule.onNodeWithTag("chapter_editor").performTextReplacement(
            "A new dawn broke over the forge. Mira lit the coals. She smiled. I will find the silver key."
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

        // 10b. Continuity check: the bible note is listed, the empty summary says
        // "Nothing found", Chapter 1 is flagged as not tied, and the promise is unpaid.
        composeRule.onNodeWithTag("back_button").performClick()
        waitForTag("chapters_list")
        composeRule.onNodeWithTag("tab_overview").performClick()
        waitForTag("overview_list")
        scrollToTag("overview_list", "open_continuity_check")
        composeRule.onNodeWithTag("open_continuity_check").performClick()
        waitForTag("continuity_list")
        waitForText("Continuity check")
        scrollToTag("continuity_list", "continuity_bible_0")
        waitForText("Mira carries her father's key.", 10_000)
        scrollToTag("continuity_list", "continuity_summary_empty")
        waitForTagText("continuity_summary_empty", "Nothing found")
        scrollToTag("continuity_list", "continuity_untied_1")
        waitForTagText("continuity_untied_1", "not tied to any arc goal or beat")
        scrollToTag("continuity_list", "continuity_promise_0")
        waitForTagText("continuity_promise_0", "I will find the silver key.")
        waitForTagText("continuity_promise_0", "No later chapter repeats enough of its key words")
        scrollToTag("continuity_list", "continuity_registered_summary")
        waitForTagText("continuity_registered_summary", "1 registered promise(s) are not tied to a payoff chapter yet")
        scrollToTag("continuity_list", "continuity_registered_promise_0")
        waitForTagText("continuity_registered_promise_0", "No payoff chapter is tied yet")
        composeRule.onNodeWithTag("back_button").performClick()

        // 10b2. Tie the registered promise to Chapter 2 in the promise register. The continuity
        // check then says every registered promise is tied.
        waitForTag("overview_list")
        scrollToTag("overview_list", "open_promises")
        composeRule.onNodeWithTag("open_promises").performClick()
        waitForTag("promises_list")
        scrollToTag("promises_list", "promise_edit_0")
        composeRule.onNodeWithTag("promise_edit_0").performClick()
        waitForTag("promise_payoff_2")
        composeRule.onNodeWithTag("promise_payoff_2").performScrollTo().performClick()
        composeRule.onNodeWithTag("promise_save").performClick()
        waitForTagText("promise_card_0", "Paid off in Chapter 2")
        composeRule.onNodeWithTag("back_button").performClick()
        waitForTag("overview_list")
        scrollToTag("overview_list", "open_continuity_check")
        composeRule.onNodeWithTag("open_continuity_check").performClick()
        waitForTag("continuity_list")
        scrollToTag("continuity_list", "continuity_registered_empty")
        waitForTagText("continuity_registered_empty", "Nothing found. All 1 registered promise(s) are tied to a payoff chapter.")
        composeRule.onNodeWithTag("back_button").performClick()

        // 10c. Chapter 2 has a blank purpose but is mapped to the beat Custom Hook, so its
        // beat purpose is used: the chapter shows the beat and Generate is enabled.
        waitForTag("overview_list")
        composeRule.onNodeWithTag("tab_chapters").performClick()
        waitForTag("chapters_list")
        scrollToTag("chapters_list", "open_chapter_2")
        composeRule.onNodeWithTag("open_chapter_2").performClick()
        waitForTag("chapter_purpose_from_beat")
        waitForTagText("chapter_purpose_from_beat", "Custom Hook")
        waitForTagText("chapter_beat_info", "Custom Hook")
        waitUntilEnabled("chapter_generate")
        composeRule.onNodeWithTag("back_button").performClick()

        // 11. Restore version 1 on Chapter 1: adds version 4 and keeps version 1.
        waitForTag("chapters_list")
        scrollToTag("chapters_list", "open_chapter_1")
        composeRule.onNodeWithTag("open_chapter_1").performClick()
        waitForTag("chapter_versions_button")
        composeRule.onNodeWithTag("chapter_versions_button").performClick()
        waitForTag("restore_version_1")
        composeRule.onNodeWithTag("restore_version_1").performScrollTo().performClick()
        waitForText("Restored version 1 as new version 4.", 15_000)
        waitForEditorText("The forge fire woke Mira.", 15_000)
        composeRule.onNodeWithTag("chapter_versions_button").performClick()
        waitForTag("version_item_1")
        waitForTag("version_item_4")
        composeRule.onNodeWithText("Close").performClick()

        // 12. The chapter generation prompt sent to the provider included the craft tools.
        val generateBody = providerBodies.firstOrNull { it.contains("Write chapter 1 from the start") }
        assertTrue("Expected a chapter 1 generation request", generateBody != null)
        assertTrue("Scene and sequel plan missing from prompt", generateBody!!.contains("[SCENE AND SEQUEL PLAN FOR THIS CHAPTER]"))
        assertTrue(generateBody.contains("Reach the bell rope"))
        assertTrue(generateBody.contains("[TRY-FAIL CYCLES]"))
        assertTrue(generateBody.contains("Find the silver key"))
        assertTrue(generateBody.contains("[PROMISE AND PAYOFF REGISTER]"))
        assertTrue(generateBody.contains("I will find the silver key."))

        // Only the connection test and two streaming calls should have reached the provider.
        assertTrue("Expected 3 provider requests, got ${requestCount.get()}", requestCount.get() == 3)
    }
}
