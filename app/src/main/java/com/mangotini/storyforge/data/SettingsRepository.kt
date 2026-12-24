package com.mangotini.storyforge.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mangotini.storyforge.ai.AiException
import com.mangotini.storyforge.ai.AppSettings
import com.mangotini.storyforge.ai.DEFAULT_CONTEXT_BUDGET
import com.mangotini.storyforge.ai.ProviderProfile
import com.mangotini.storyforge.ai.ProviderSettings
import com.mangotini.storyforge.ai.ProviderType
import com.mangotini.storyforge.ai.ProviderValidator
import com.mangotini.storyforge.security.SecretCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "story_forge_settings")

/** Saved state of the in-app updater: last check day and the dismissed version and build. */
data class UpdatePreferences(
    val lastCheckDay: Long?,
    val dismissedKey: String?
)

class SettingsRepository(
    private val context: Context,
    private val secrets: SecretCipher
) {
    val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> mapSettings(prefs) }

    /**
     * Saves the visible provider fields and, when [newApiKey] is not blank, encrypts
     * and stores the key. When [clearApiKey] is true an existing key is removed.
     */
    suspend fun saveProfile(
        type: ProviderType,
        baseUrl: String,
        model: String,
        contextBudget: Int,
        allowLocalHttp: Boolean,
        newApiKey: String?,
        clearApiKey: Boolean
    ) {
        val trimmedKey = newApiKey?.trim().orEmpty()
        val encryptedKey = if (trimmedKey.isNotEmpty()) {
            try {
                secrets.encrypt(trimmedKey)
            } catch (_: Exception) {
                throw AiException("Could not save the API key securely on this phone. Nothing was saved.")
            }
        } else {
            null
        }
        context.settingsDataStore.edit { prefs ->
            prefs[baseUrlKey(type)] = baseUrl.trim()
            prefs[modelKey(type)] = model.trim()
            prefs[budgetKey(type)] = contextBudget
            prefs[localHttpKey(type)] = allowLocalHttp
            if (encryptedKey != null) {
                prefs[secretKey(type)] = encryptedKey
            } else if (clearApiKey) {
                prefs.remove(secretKey(type))
            }
        }
    }

    suspend fun setActiveProvider(type: ProviderType?) {
        context.settingsDataStore.edit { prefs ->
            if (type == null) prefs.remove(ACTIVE_PROVIDER) else prefs[ACTIVE_PROVIDER] = type.name
        }
    }

    suspend fun clearApiKey(type: ProviderType) {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(secretKey(type))
        }
    }

    /** State of the updater: the last day a check ran and the version the user dismissed. */
    suspend fun readUpdatePreferences(): UpdatePreferences {
        val prefs = context.settingsDataStore.data
            .catch { error ->
                if (error is IOException) emit(emptyPreferences()) else throw error
            }
            .first()
        return UpdatePreferences(
            lastCheckDay = prefs[UPDATE_LAST_CHECK_DAY],
            dismissedKey = prefs[UPDATE_DISMISSED_KEY]
        )
    }

    suspend fun setUpdateLastCheckDay(day: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[UPDATE_LAST_CHECK_DAY] = day
        }
    }

    suspend fun setDismissedUpdateKey(key: String?) {
        context.settingsDataStore.edit { prefs ->
            if (key == null) prefs.remove(UPDATE_DISMISSED_KEY) else prefs[UPDATE_DISMISSED_KEY] = key
        }
    }

    /** Returns a usable profile for the active provider or throws a plain-English error. */
    suspend fun activeProfileOrThrow(): ProviderProfile {
        val prefs = context.settingsDataStore.data.first()
        val settings = mapSettings(prefs)
        val type = settings.active
            ?: throw AiException("No AI provider is set. Open Settings and add one.")
        val provider = settings.provider(type)
        val problem = ProviderValidator.settingsProblem(
            type = type,
            baseUrl = provider.baseUrl,
            model = provider.model,
            contextBudget = provider.contextBudget,
            allowLocalHttp = provider.allowLocalHttp,
            hasKey = provider.hasKey
        )
        if (problem != null) {
            throw AiException("The active provider is not ready: $problem Open Settings to fix it.")
        }
        return ProviderProfile(
            type = type,
            baseUrl = provider.baseUrl,
            model = provider.model,
            apiKey = readKey(prefs, type, required = type != ProviderType.OPENAI),
            contextBudget = provider.contextBudget,
            allowLocalHttp = provider.allowLocalHttp
        )
    }

    /** Returns the saved profile for [type] if it is ready, or throws the reason it is not. */
    suspend fun savedProfileOrThrow(type: ProviderType): ProviderProfile {
        val prefs = context.settingsDataStore.data.first()
        val provider = mapSettings(prefs).provider(type)
        val problem = ProviderValidator.settingsProblem(
            type = type,
            baseUrl = provider.baseUrl,
            model = provider.model,
            contextBudget = provider.contextBudget,
            allowLocalHttp = provider.allowLocalHttp,
            hasKey = provider.hasKey
        )
        if (problem != null) throw AiException(problem)
        return ProviderProfile(
            type = type,
            baseUrl = provider.baseUrl,
            model = provider.model,
            apiKey = readKey(prefs, type, required = type != ProviderType.OPENAI),
            contextBudget = provider.contextBudget,
            allowLocalHttp = provider.allowLocalHttp
        )
    }

    private fun readKey(prefs: Preferences, type: ProviderType, required: Boolean): String? {
        val encrypted = prefs[secretKey(type)] ?: return null
        val decrypted = secrets.decrypt(encrypted)
        if (decrypted.isNullOrBlank()) {
            throw AiException("The saved API key cannot be read on this phone. Enter it again in Settings.")
        }
        if (required && decrypted.isBlank()) throw AiException("Enter an API key.")
        return decrypted
    }

    private fun mapSettings(prefs: Preferences): AppSettings {
        val active = prefs[ACTIVE_PROVIDER]?.let { name -> ProviderType.entries.firstOrNull { it.name == name } }
        val providers = ProviderType.entries.associateWith { type ->
            ProviderSettings(
                type = type,
                baseUrl = prefs[baseUrlKey(type)] ?: "",
                model = prefs[modelKey(type)] ?: "",
                contextBudget = prefs[budgetKey(type)] ?: DEFAULT_CONTEXT_BUDGET,
                allowLocalHttp = prefs[localHttpKey(type)] ?: false,
                hasKey = prefs[secretKey(type)] != null
            )
        }
        return AppSettings(active = active, providers = providers)
    }

    private companion object {
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val UPDATE_LAST_CHECK_DAY = longPreferencesKey("update_last_check_day")
        val UPDATE_DISMISSED_KEY = stringPreferencesKey("update_dismissed_key")

        fun baseUrlKey(type: ProviderType) = stringPreferencesKey("base_url_${type.name}")
        fun modelKey(type: ProviderType) = stringPreferencesKey("model_${type.name}")
        fun budgetKey(type: ProviderType) = intPreferencesKey("context_budget_${type.name}")
        fun localHttpKey(type: ProviderType) = booleanPreferencesKey("allow_local_http_${type.name}")
        fun secretKey(type: ProviderType) = stringPreferencesKey("api_key_encrypted_${type.name}")
    }
}
