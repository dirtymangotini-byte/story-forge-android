package com.mangotini.storyforge.ai

import com.mangotini.storyforge.core.TokenEstimator
import com.mangotini.storyforge.data.Chapter
import com.mangotini.storyforge.data.SettingsRepository
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.SubArc
import kotlinx.coroutines.flow.Flow

class AiService(
    private val settingsRepository: SettingsRepository,
    private val client: AiClient = AiClient()
) {
    suspend fun activeProfile(): ProviderProfile = settingsRepository.activeProfileOrThrow()

    suspend fun savedProfile(type: ProviderType): ProviderProfile = settingsRepository.savedProfileOrThrow(type)

    suspend fun testConnection(profile: ProviderProfile): String = client.testConnection(profile)

    fun stream(profile: ProviderProfile, system: String, user: String, maxTokens: Int): Flow<StreamChunk> =
        client.stream(profile, system, user, maxTokens)

    suspend fun proposeArcGoals(story: Story): ArcGoalProposal {
        val profile = settingsRepository.activeProfileOrThrow()
        val prompt = AiPrompts.arcGoals(story)
        val raw = complete(profile, prompt.system, prompt.user, outputTokens = 500)
        return AiPrompts.parseArcGoals(raw)
    }

    suspend fun suggestTarget(
        story: Story,
        allSubArcs: List<SubArc>,
        existingChapters: List<Chapter>,
        chapter: Chapter,
        characters: List<com.mangotini.storyforge.data.CharacterEntity> = emptyList(),
        places: List<com.mangotini.storyforge.data.PlaceEntity> = emptyList()
    ): TargetProposal {
        val profile = settingsRepository.activeProfileOrThrow()
        val characterLines = characters.map { character ->
            buildString {
                append(character.name.trim())
                if (character.role.isNotBlank()) append(" (${character.role.trim()})")
                if (character.description.isNotBlank()) append(": ${character.description.trim()}")
                if (character.want.isNotBlank()) append("; wants: ${character.want.trim()}")
                if (character.need.isNotBlank()) append("; needs: ${character.need.trim()}")
            }
        }.filter { it.isNotBlank() }
        val placeLines = places.map { place ->
            if (place.description.isNotBlank()) "${place.name.trim()}: ${place.description.trim()}" else place.name.trim()
        }.filter { it.isNotBlank() }
        val prompt = AiPrompts.targetWithBible(
            story = story,
            subArcs = allSubArcs,
            existingChapters = existingChapters,
            chapter = chapter,
            characterLines = characterLines,
            placeLines = placeLines
        )
        val raw = complete(profile, prompt.system, prompt.user, outputTokens = 600)
        return AiPrompts.parseTarget(raw, allSubArcs)
    }

    suspend fun updateSummary(story: Story, finishedChapter: Chapter, chapterText: String): String {
        val profile = settingsRepository.activeProfileOrThrow()
        val prompt = AiPrompts.summary(story, finishedChapter, chapterText)
        val raw = complete(profile, prompt.system, prompt.user, outputTokens = 600)
        return AiPrompts.parseSummary(raw)
    }

    private suspend fun complete(
        profile: ProviderProfile,
        system: String,
        user: String,
        outputTokens: Int
    ): String {
        val estimated = TokenEstimator.estimateRequest(system, user)
        val available = profile.contextBudget - outputTokens
        if (estimated > available) {
            throw AiException(
                "This request needs about $estimated input tokens plus $outputTokens tokens for the reply, " +
                    "but the context budget is ${profile.contextBudget}. Raise the context budget in Settings " +
                    "or shorten the request."
            )
        }
        val text = StringBuilder()
        client.stream(profile, system, user, outputTokens).collect { chunk ->
            if (chunk is StreamChunk.Text) text.append(chunk.text)
        }
        val result = text.toString().trim()
        if (result.isEmpty()) {
            throw AiException("The provider returned no text. Nothing was changed.")
        }
        return result
    }
}
