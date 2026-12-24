package com.mangotini.storyforge

import android.app.Application
import android.content.Context
import com.mangotini.storyforge.ai.AiClient
import com.mangotini.storyforge.ai.AiService
import com.mangotini.storyforge.data.SettingsRepository
import com.mangotini.storyforge.data.StoryDatabase
import com.mangotini.storyforge.data.StoryRepository
import com.mangotini.storyforge.security.SecretCipher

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
}
