package com.mangotini.storyforge

import android.app.Application
import android.content.Context
import com.mangotini.storyforge.ai.AiClient
import com.mangotini.storyforge.ai.AiService
import com.mangotini.storyforge.data.SettingsRepository
import com.mangotini.storyforge.data.StoryDatabase
import com.mangotini.storyforge.data.StoryRepository
import com.mangotini.storyforge.security.SecretCipher
import com.mangotini.storyforge.updates.UpdateCheck
import com.mangotini.storyforge.updates.UpdateManager

class StoryForgeApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    val database: StoryDatabase = StoryDatabase.create(context)
    val secretCipher: SecretCipher = SecretCipher()
    val settingsRepository: SettingsRepository = SettingsRepository(context, secretCipher)
    val storyRepository: StoryRepository = StoryRepository(database)
    val aiClient: AiClient = AiClient()
    val aiService: AiService = AiService(settingsRepository, aiClient)

    /**
     * Test seam: the instrumentation journey points this at a local MockWebServer. In the app
     * it always stays at GitHub.
     */
    @Volatile
    var updateApiBaseUrl: String = UpdateCheck.API_BASE_URL
    val updateManager: UpdateManager = UpdateManager(context) { updateApiBaseUrl }
}
