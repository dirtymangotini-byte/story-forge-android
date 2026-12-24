package com.mangotini.storyforge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mangotini.storyforge.AppContainer
import com.mangotini.storyforge.ai.AppSettings
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

enum class StoryTab(val label: String) {
    OVERVIEW("Overview"),
    BIBLE("Bible"),
    ARCS("Arcs"),
    CHAPTERS("Chapters")
}

sealed interface Screen {
    data object Home : Screen
    data object Wizard : Screen
    data object Settings : Screen
    data class Story(val storyId: Long, val tab: StoryTab = StoryTab.OVERVIEW) : Screen
    data class Chapter(val storyId: Long, val chapterId: Long) : Screen
}

class MainViewModel(private val repository: StoryRepository) : ViewModel() {
    val stories: StateFlow<List<Story>> = repository.observeStories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()

    fun openWizard() {
        stack.add(Screen.Wizard)
    }

    fun openSettings() {
        stack.add(Screen.Settings)
    }

    fun openStory(storyId: Long) {
        stack.add(Screen.Story(storyId, StoryTab.OVERVIEW))
    }

    fun openChapter(storyId: Long, chapterId: Long) {
        stack.add(Screen.Chapter(storyId, chapterId))
    }

    fun onStoryCreated(storyId: Long) {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        stack.add(Screen.Story(storyId, StoryTab.OVERVIEW))
    }

    fun selectTab(storyId: Long, tab: StoryTab) {
        val top = stack.lastOrNull()
        if (top is Screen.Story && top.storyId == storyId && top.tab != tab) {
            stack[stack.lastIndex] = top.copy(tab = tab)
        }
    }

    fun goBack(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun returnHome() {
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
}

@Composable
fun StoryForgeRoot(container: AppContainer) {
    val viewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer { MainViewModel(container.storyRepository) }
        }
    )
    val stories by viewModel.stories.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val screen = viewModel.current

    BackHandler(enabled = screen !is Screen.Home) {
        viewModel.goBack()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val active = screen) {
            Screen.Home -> HomeScreen(
                stories = stories,
                settings = settings,
                onNewStory = viewModel::openWizard,
                onOpenStory = viewModel::openStory,
                onOpenSettings = viewModel::openSettings
            )
            Screen.Wizard -> WizardScreen(
                container = container,
                settings = settings,
                onBack = { viewModel.goBack() },
                onCreated = viewModel::onStoryCreated
            )
            Screen.Settings -> SettingsScreen(
                container = container,
                settings = settings,
                onBack = { viewModel.goBack() }
            )
            is Screen.Story -> StoryScreen(
                container = container,
                storyId = active.storyId,
                initialTab = active.tab,
                settings = settings,
                onBack = { viewModel.goBack() },
                onSelectTab = { tab -> viewModel.selectTab(active.storyId, tab) },
                onOpenChapter = { storyId, chapterId -> viewModel.openChapter(storyId, chapterId) },
                onOpenSettings = viewModel::openSettings,
                onStoryDeleted = viewModel::returnHome
            )
            is Screen.Chapter -> ChapterScreen(
                container = container,
                storyId = active.storyId,
                chapterId = active.chapterId,
                settings = settings,
                onBack = { viewModel.goBack() },
                onOpenSettings = viewModel::openSettings
            )
        }
    }
}
