package com.mangotini.storyforge.ui

import android.content.Intent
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
import com.mangotini.storyforge.BuildConfig
import com.mangotini.storyforge.ai.AppSettings
import com.mangotini.storyforge.data.SettingsRepository
import com.mangotini.storyforge.data.Story
import com.mangotini.storyforge.data.StoryRepository
import com.mangotini.storyforge.updates.UpdateCheck
import com.mangotini.storyforge.updates.UpdateInfo
import com.mangotini.storyforge.updates.UpdateManager
import com.mangotini.storyforge.updates.UpdateResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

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
    data object WhatsNew : Screen
    data class Story(val storyId: Long, val tab: StoryTab = StoryTab.OVERVIEW) : Screen
    data class Chapter(val storyId: Long, val chapterId: Long) : Screen
    data class BeatSheet(val storyId: Long) : Screen
    data class ContinuityCheck(val storyId: Long) : Screen
    data class SceneSequel(val storyId: Long) : Screen
    data class TryFail(val storyId: Long) : Screen
    data class Promises(val storyId: Long) : Screen
}

/** State of the in-app updater that talks to GitHub Releases. */
data class UpdateUiState(
    val info: UpdateInfo? = null,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadedPath: String? = null,
    val message: String? = null
)

class MainViewModel(
    private val repository: StoryRepository,
    private val settingsRepository: SettingsRepository,
    private val updates: UpdateManager,
    private val installedVersionName: String = BuildConfig.VERSION_NAME,
    private val installedVersionCode: Int = BuildConfig.VERSION_CODE,
    private val todayEpochDay: () -> Long = { LocalDate.now().toEpochDay() }
) : ViewModel() {
    val stories: StateFlow<List<Story>> = repository.observeStories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()

    private val _update = MutableStateFlow(UpdateUiState())
    val update: StateFlow<UpdateUiState> = _update

    init {
        // One quiet check at app start, at most once a day, never blocking the UI.
        viewModelScope.launch { autoCheckForUpdate() }
    }

    private suspend fun autoCheckForUpdate() {
        val prefs = settingsRepository.readUpdatePreferences()
        val today = todayEpochDay()
        if (!UpdateCheck.shouldAutoCheck(prefs.lastCheckDay, today)) return
        settingsRepository.setUpdateLastCheckDay(today)
        when (val result = updates.fetchLatest()) {
            is UpdateResult.Ok -> {
                val info = result.value
                if (UpdateCheck.isNewer(info, installedVersionName, installedVersionCode) && info.key != prefs.dismissedKey) {
                    _update.update { it.copy(info = info, message = null) }
                }
            }
            is UpdateResult.Error -> Unit // Quiet on the automatic check; manual check shows errors.
        }
    }

    /** Manual "Check for updates". Shows "You are up to date" or the new version and its notes. */
    fun checkForUpdates() {
        viewModelScope.launch {
            _update.update {
                it.copy(checking = true, downloading = false, downloadedPath = null, message = null, info = null)
            }
            settingsRepository.setUpdateLastCheckDay(todayEpochDay())
            when (val result = updates.fetchLatest()) {
                is UpdateResult.Ok -> {
                    val info = result.value
                    if (UpdateCheck.isNewer(info, installedVersionName, installedVersionCode)) {
                        settingsRepository.setDismissedUpdateKey(null)
                        _update.update {
                            it.copy(
                                checking = false,
                                info = info,
                                message = "Version ${info.versionName} (build ${info.buildNumber}) is ready to download."
                            )
                        }
                    } else {
                        _update.update {
                            it.copy(checking = false, info = null, message = "You are up to date.")
                        }
                    }
                }
                is UpdateResult.Error -> _update.update {
                    it.copy(checking = false, message = result.message)
                }
            }
        }
    }

    /** Dismisses the offered update for this version and build. */
    fun dismissUpdate() {
        val info = _update.value.info ?: return
        viewModelScope.launch {
            settingsRepository.setDismissedUpdateKey(info.key)
            _update.update { it.copy(info = null, message = null, downloadedPath = null) }
        }
    }

    /** Downloads the APK to the cache and checks it opens as a Story Forge package. */
    fun downloadUpdate() {
        val info = _update.value.info ?: return
        if (_update.value.downloading) return
        viewModelScope.launch {
            _update.update { it.copy(downloading = true, message = "Downloading the update…") }
            when (val result = updates.downloadApk(info.apkUrl)) {
                is UpdateResult.Ok -> _update.update {
                    it.copy(
                        downloading = false,
                        downloadedPath = result.value.absolutePath,
                        message = "Update downloaded. Tap Install update to open the Android installer."
                    )
                }
                is UpdateResult.Error -> _update.update {
                    it.copy(downloading = false, message = result.message)
                }
            }
        }
    }

    /** True when Android allows Story Forge to open its own update installer. */
    fun canInstallUpdates(): Boolean = updates.canInstall()

    /** Opens the Android installer for the downloaded APK. Only called from an Install tap. */
    fun installDownloadedUpdate() {
        val path = _update.value.downloadedPath ?: return
        when (val result = updates.install(File(path))) {
            is UpdateResult.Ok -> _update.update {
                it.copy(message = "Follow the Android installer to finish the update.")
            }
            is UpdateResult.Error -> _update.update {
                it.copy(message = result.message)
            }
        }
    }

    /** Android settings page where the user allows installs from Story Forge. */
    fun installPermissionSettingsIntent(): Intent = updates.installSettingsIntent()

    /** Result of returning from the install-permission settings page. */
    fun onInstallPermissionResult(granted: Boolean) {
        if (_update.value.info == null) return
        _update.update {
            it.copy(
                message = when {
                    granted && it.downloadedPath != null ->
                        "Install permission is on. Tap Install update to open the Android installer."
                    granted -> "Install permission is on."
                    else -> "Install permission is still off. Story Forge needs it to install an update."
                }
            )
        }
    }

    fun openWizard() {
        stack.add(Screen.Wizard)
    }

    fun openSettings() {
        stack.add(Screen.Settings)
    }

    fun openWhatsNew() {
        stack.add(Screen.WhatsNew)
    }

    fun openStory(storyId: Long) {
        stack.add(Screen.Story(storyId, StoryTab.OVERVIEW))
    }

    fun openChapter(storyId: Long, chapterId: Long) {
        stack.add(Screen.Chapter(storyId, chapterId))
    }

    fun openBeatSheet(storyId: Long) {
        stack.add(Screen.BeatSheet(storyId))
    }

    fun openContinuityCheck(storyId: Long) {
        stack.add(Screen.ContinuityCheck(storyId))
    }

    fun openSceneSequel(storyId: Long) {
        stack.add(Screen.SceneSequel(storyId))
    }

    fun openTryFail(storyId: Long) {
        stack.add(Screen.TryFail(storyId))
    }

    fun openPromises(storyId: Long) {
        stack.add(Screen.Promises(storyId))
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
            initializer {
                MainViewModel(
                    repository = container.storyRepository,
                    settingsRepository = container.settingsRepository,
                    updates = container.updateManager
                )
            }
        }
    )
    val stories by viewModel.stories.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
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
                update = update,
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
                update = update,
                onCheckForUpdates = viewModel::checkForUpdates,
                onDownloadUpdate = viewModel::downloadUpdate,
                onInstallUpdate = viewModel::installDownloadedUpdate,
                canInstallUpdates = viewModel::canInstallUpdates,
                onDismissUpdate = viewModel::dismissUpdate,
                onInstallPermissionResult = viewModel::onInstallPermissionResult,
                installSettingsIntent = viewModel::installPermissionSettingsIntent,
                onOpenWhatsNew = viewModel::openWhatsNew,
                onBack = { viewModel.goBack() }
            )
            Screen.WhatsNew -> WhatsNewScreen(onBack = { viewModel.goBack() })
            is Screen.Story -> StoryScreen(
                container = container,
                storyId = active.storyId,
                initialTab = active.tab,
                settings = settings,
                onBack = { viewModel.goBack() },
                onSelectTab = { tab -> viewModel.selectTab(active.storyId, tab) },
                onOpenChapter = { storyId, chapterId -> viewModel.openChapter(storyId, chapterId) },
                onOpenBeatSheet = { viewModel.openBeatSheet(active.storyId) },
                onOpenContinuityCheck = { viewModel.openContinuityCheck(active.storyId) },
                onOpenSceneSequel = { viewModel.openSceneSequel(active.storyId) },
                onOpenTryFail = { viewModel.openTryFail(active.storyId) },
                onOpenPromises = { viewModel.openPromises(active.storyId) },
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
            is Screen.BeatSheet -> BeatSheetScreen(
                container = container,
                storyId = active.storyId,
                onBack = { viewModel.goBack() }
            )
            is Screen.ContinuityCheck -> ContinuityCheckScreen(
                container = container,
                storyId = active.storyId,
                onBack = { viewModel.goBack() }
            )
            is Screen.SceneSequel -> SceneSequelScreen(
                container = container,
                storyId = active.storyId,
                onBack = { viewModel.goBack() }
            )
            is Screen.TryFail -> TryFailScreen(
                container = container,
                storyId = active.storyId,
                onBack = { viewModel.goBack() }
            )
            is Screen.Promises -> PromisesScreen(
                container = container,
                storyId = active.storyId,
                onBack = { viewModel.goBack() }
            )
        }
    }
}
