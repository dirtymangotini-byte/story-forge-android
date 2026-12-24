package com.mangotini.storyforge.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderModelsTest {

    @Test
    fun httpsUrlIsAcceptedAndNormalized() {
        val result = ProviderValidator.validateBaseUrl("  https://api.openai.com/v1/  ", allowLocalHttp = false)
        assertEquals(UrlResult.Valid("https://api.openai.com/v1"), result)
    }

    @Test
    fun localHttpNeedsExplicitSwitch() {
        val blocked = ProviderValidator.validateBaseUrl("http://127.0.0.1:11434/v1", allowLocalHttp = false)
        assertTrue(blocked is UrlResult.Invalid)
        assertTrue((blocked as UrlResult.Invalid).message.contains("Allow local HTTP"))

        val allowed = ProviderValidator.validateBaseUrl("http://127.0.0.1:11434/v1", allowLocalHttp = true)
        assertEquals(UrlResult.Valid("http://127.0.0.1:11434/v1"), allowed)
    }

    @Test
    fun nonLocalHttpIsRejectedEvenWithSwitch() {
        val result = ProviderValidator.validateBaseUrl("http://example.com/v1", allowLocalHttp = true)
        assertTrue(result is UrlResult.Invalid)
        assertTrue((result as UrlResult.Invalid).message.contains("local network"))
    }

    @Test
    fun localHostsAreRecognized() {
        assertTrue(ProviderValidator.isLocalHost("localhost"))
        assertTrue(ProviderValidator.isLocalHost("127.0.0.1"))
        assertTrue(ProviderValidator.isLocalHost("192.168.1.50"))
        assertTrue(ProviderValidator.isLocalHost("10.0.0.8"))
        assertTrue(ProviderValidator.isLocalHost("172.20.3.4"))
        assertTrue(ProviderValidator.isLocalHost("ollama-box"))
        assertTrue(ProviderValidator.isLocalHost("studio.local"))
        assertFalse(ProviderValidator.isLocalHost("8.8.8.8"))
        assertFalse(ProviderValidator.isLocalHost("api.openai.com"))
    }

    @Test
    fun missingUrlAndCredentialsInUrlAreRejected() {
        assertTrue(ProviderValidator.validateBaseUrl("", false) is UrlResult.Invalid)
        assertTrue(ProviderValidator.validateBaseUrl("not a url", false) is UrlResult.Invalid)
        val credentialUrl = ProviderValidator.validateBaseUrl("https://user:pass@api.example.com/v1", false)
        assertTrue(credentialUrl is UrlResult.Invalid)
        assertTrue((credentialUrl as UrlResult.Invalid).message.contains("key or password"))
    }

    @Test
    fun requiredKeysAndBudgetAreChecked() {
        val noKey = ProviderValidator.settingsProblem(ProviderType.ANTHROPIC, "", "claude-test", 8192, false, false)
        assertEquals("Enter an API key.", noKey)
        val ok = ProviderValidator.settingsProblem(ProviderType.ANTHROPIC, "", "claude-test", 8192, false, true)
        assertNull(ok)
        val openAiNoKey = ProviderValidator.settingsProblem(
            ProviderType.OPENAI, "https://api.openai.com/v1", "gpt-test", 8192, false, false
        )
        assertNull(openAiNoKey)
        assertNotNull(ProviderValidator.settingsProblem(ProviderType.OPENAI, "", "gpt-test", 8192, false, false))
        assertNotNull(ProviderValidator.settingsProblem(ProviderType.OPENAI, "https://x.test/v1", "gpt-test", 100, false, false))
        assertNotNull(ProviderValidator.settingsProblem(ProviderType.GEMINI, "", " ", 8192, false, true))
    }

    @Test
    fun activeProviderStateReportsReadiness() {
        val unset = AppSettings()
        assertTrue(unset.activeProviderState() is ActiveProviderState.None)

        val notReady = AppSettings(
            active = ProviderType.OPENAI,
            providers = mapOf(
                ProviderType.OPENAI to ProviderSettings(ProviderType.OPENAI, baseUrl = "", model = "local-model")
            )
        )
        val state = notReady.activeProviderState()
        assertTrue(state is ActiveProviderState.NotReady)

        val ready = AppSettings(
            active = ProviderType.OPENAI,
            providers = mapOf(
                ProviderType.OPENAI to ProviderSettings(
                    type = ProviderType.OPENAI,
                    baseUrl = "https://api.openai.com/v1",
                    model = "gpt-test",
                    contextBudget = 8192
                )
            )
        )
        val readyState = ready.activeProviderState()
        assertTrue(readyState is ActiveProviderState.Ready)
        assertEquals("gpt-test", (readyState as ActiveProviderState.Ready).model)
    }
}
