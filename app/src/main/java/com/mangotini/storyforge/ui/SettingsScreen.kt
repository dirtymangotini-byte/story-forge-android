package com.mangotini.storyforge.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mangotini.storyforge.AppContainer
import com.mangotini.storyforge.BuildConfig
import com.mangotini.storyforge.ai.ActiveProviderState
import com.mangotini.storyforge.ai.AppSettings
import com.mangotini.storyforge.ai.MAX_CONTEXT_BUDGET
import com.mangotini.storyforge.ai.MIN_CONTEXT_BUDGET
import com.mangotini.storyforge.ai.ProviderSettings
import com.mangotini.storyforge.ai.ProviderType
import com.mangotini.storyforge.ai.ProviderValidator
import com.mangotini.storyforge.ai.UrlResult
import com.mangotini.storyforge.ai.activeProviderState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class ProviderForm(
    val baseUrl: String = "",
    val model: String = "",
    val budgetText: String = "8192",
    val allowLocalHttp: Boolean = false,
    val keyInput: String = ""
) {
    companion object {
        fun from(settings: ProviderSettings): ProviderForm = ProviderForm(
            baseUrl = settings.baseUrl,
            model = settings.model,
            budgetText = settings.contextBudget.toString(),
            allowLocalHttp = settings.allowLocalHttp,
            keyInput = ""
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    settings: AppSettings,
    update: UpdateUiState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    canInstallUpdates: () -> Boolean,
    onDismissUpdate: () -> Unit,
    onInstallPermissionResult: (Boolean) -> Unit,
    installSettingsIntent: () -> android.content.Intent,
    onOpenWhatsNew: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { onInstallPermissionResult(canInstallUpdates()) }
    var showInstallPermissionDialog by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(ProviderType.OPENAI) }
    var form by remember(selected) { mutableStateOf(ProviderForm.from(settings.provider(selected))) }
    var busy by remember(selected) { mutableStateOf(false) }
    var error by remember(selected) { mutableStateOf<UiError?>(null) }
    var success by remember(selected) { mutableStateOf<String?>(null) }
    var confirmRemoveKey by remember { mutableStateOf(false) }

    LaunchedEffect(selected) {
        form = ProviderForm.from(settings.provider(selected))
        error = null
        success = null
    }

    val saved = settings.provider(selected)
    val activeState = settings.activeProviderState()

    fun saveAndTest() {
        if (busy) return
        error = null
        success = null
        val normalizedBase: String
        if (selected == ProviderType.OPENAI) {
            when (val checked = ProviderValidator.validateBaseUrl(form.baseUrl, form.allowLocalHttp)) {
                is UrlResult.Invalid -> {
                    error = UiError(checked.message)
                    return
                }
                is UrlResult.Valid -> normalizedBase = checked.normalizedBaseUrl
            }
        } else {
            normalizedBase = ""
        }
        val model = form.model.trim()
        val budget = form.budgetText.trim().toIntOrNull()
        if (budget == null) {
            error = UiError("Context budget must be a whole number from $MIN_CONTEXT_BUDGET to $MAX_CONTEXT_BUDGET.")
            return
        }
        val hasKey = form.keyInput.isNotBlank() || saved.hasKey
        val problem = ProviderValidator.settingsProblem(
            type = selected,
            baseUrl = normalizedBase,
            model = model,
            contextBudget = budget,
            allowLocalHttp = form.allowLocalHttp,
            hasKey = hasKey
        )
        if (problem != null) {
            error = UiError(problem)
            return
        }
        busy = true
        val newKey = form.keyInput.trim().takeIf { it.isNotEmpty() }
        var savedOk = false
        scope.launch {
            try {
                container.settingsRepository.saveProfile(
                    type = selected,
                    baseUrl = normalizedBase,
                    model = model,
                    contextBudget = budget,
                    allowLocalHttp = if (selected == ProviderType.OPENAI) form.allowLocalHttp else false,
                    newApiKey = newKey,
                    clearApiKey = false
                )
                savedOk = true
                form = form.copy(
                    baseUrl = normalizedBase,
                    model = model,
                    budgetText = budget.toString(),
                    allowLocalHttp = if (selected == ProviderType.OPENAI) form.allowLocalHttp else false,
                    keyInput = ""
                )
                val profile = container.settingsRepository.savedProfileOrThrow(selected)
                val answer = container.aiService.testConnection(profile)
                success = "Saved. Connection OK — ${profile.type.label} answered: \"$answer\""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val ui = e.toUiError()
                error = if (savedOk) {
                    UiError("Saved, but the connection test failed: ${ui.message}", ui.rawReply)
                } else {
                    UiError("Not saved. ${ui.message}", ui.rawReply)
                }
            } finally {
                busy = false
            }
        }
    }

    fun useProvider() {
        if (busy) return
        error = null
        success = null
        busy = true
        scope.launch {
            try {
                val profile = container.settingsRepository.savedProfileOrThrow(selected)
                container.settingsRepository.setActiveProvider(selected)
                success = "Active provider: ${profile.type.label} · ${profile.model}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val ui = e.toUiError()
                error = UiError("Could not use this provider. ${ui.message}")
            } finally {
                busy = false
            }
        }
    }

    fun removeSavedKey() {
        if (busy) return
        confirmRemoveKey = false
        busy = true
        error = null
        success = null
        scope.launch {
            try {
                container.settingsRepository.clearApiKey(selected)
                form = form.copy(keyInput = "")
                success = "Saved API key removed for ${selected.label}."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = UiError(e.message ?: "Could not remove the saved API key.")
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        topBar = {
            ForgeTopBar(title = "Settings", subtitle = "AI providers and keys", onBack = onBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Active provider") {
                val summary = when (activeState) {
                    is ActiveProviderState.None -> "No AI provider is selected yet."
                    is ActiveProviderState.NotReady -> "${activeState.type.label} is selected but not ready: ${activeState.problem}"
                    is ActiveProviderState.Ready -> "Writing with ${activeState.type.label} · model ${activeState.model} · context ${activeState.contextBudget} tokens"
                }
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = when (activeState) {
                            is ActiveProviderState.Ready -> MaterialTheme.colorScheme.primary
                            is ActiveProviderState.NotReady -> MaterialTheme.colorScheme.error
                            is ActiveProviderState.None -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).testTag("settings_active_summary")
                    )
                }
            }

            SectionCard {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "API keys are encrypted with Android Keystore and sent only to the provider you choose. " +
                            "Story text goes only to your active provider when you tap an AI action. Keys are never shown again or logged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            TabRow(
                selectedTabIndex = ProviderType.entries.indexOf(selected),
                containerColor = MaterialTheme.colorScheme.background
            ) {
                ProviderType.entries.forEach { type ->
                    Tab(
                        selected = selected == type,
                        onClick = { if (!busy) selected = type },
                        text = { Text(type.label, maxLines = 1) },
                        modifier = Modifier.testTag("settings_tab_${type.name.lowercase()}")
                    )
                }
            }

            SectionCard(
                title = selected.label,
                action = {
                    if (saved.hasKey) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            Text(
                                "KEY SAVED",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            ) {
                if (selected == ProviderType.OPENAI) {
                    LabeledField(
                        value = form.baseUrl,
                        onValueChange = { form = form.copy(baseUrl = it); error = null },
                        label = "Base URL",
                        placeholder = "https://api.openai.com/v1",
                        supporting = "For example https://api.openai.com/v1, or http://192.168.1.20:11434/v1 for Ollama.",
                        enabled = !busy,
                        testTag = "settings_base_url"
                    )
                } else {
                    NoticeCard(
                        when (selected) {
                            ProviderType.ANTHROPIC -> "Fixed endpoint: Anthropic Messages API (https://api.anthropic.com/v1/messages)."
                            ProviderType.GEMINI -> "Fixed endpoint: Google Gemini API (generativelanguage.googleapis.com)."
                            else -> ""
                        },
                        NoticeTone.INFO
                    )
                }
                LabeledField(
                    value = form.model,
                    onValueChange = { form = form.copy(model = it); error = null },
                    label = "Model",
                    placeholder = when (selected) {
                        ProviderType.OPENAI -> "Exact model ID, e.g. gpt-4o-mini or your local model name"
                        ProviderType.ANTHROPIC -> "Exact model ID, e.g. claude-sonnet-4-5"
                        ProviderType.GEMINI -> "Exact model ID, e.g. gemini-2.5-flash"
                    },
                    supporting = "Use the exact model ID from your provider. The app does not guess or substitute models.",
                    enabled = !busy,
                    testTag = "settings_model"
                )
                LabeledField(
                    value = form.keyInput,
                    onValueChange = { form = form.copy(keyInput = it); error = null },
                    label = if (saved.hasKey) "API key (saved, hidden) — enter a new key to replace it" else "API key",
                    placeholder = if (selected == ProviderType.OPENAI) "Optional for local servers" else "Required",
                    supporting = if (selected == ProviderType.OPENAI) {
                        "Optional for Ollama or LM Studio. Stored encrypted on this phone."
                    } else {
                        "Required. Stored encrypted with Android Keystore; never shown again or logged."
                    },
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                    testTag = "settings_api_key"
                )
                if (form.keyInput.isNotEmpty()) {
                    Text("The key is hidden as you type. Paste carefully.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (saved.hasKey) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "A key is stored for this provider.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { confirmRemoveKey = true },
                            enabled = !busy,
                            modifier = Modifier.testTag("settings_remove_key")
                        ) { Text("Remove saved key") }
                    }
                }
                LabeledField(
                    value = form.budgetText,
                    onValueChange = { form = form.copy(budgetText = it); error = null },
                    label = "Context budget (tokens)",
                    supporting = "Total input + output. Minimum $MIN_CONTEXT_BUDGET; leave headroom below the model's real limit. Default 8192.",
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "settings_budget"
                )
                if (selected == ProviderType.OPENAI) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Allow local HTTP (Ollama / LM Studio only)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Only local network addresses (localhost, 127.0.0.1, 192.168.x.x, 10.x.x.x, 172.16-31.x.x) are accepted over HTTP. All other addresses must use HTTPS.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = form.allowLocalHttp,
                            onCheckedChange = { form = form.copy(allowLocalHttp = it); error = null },
                            enabled = !busy,
                            modifier = Modifier.testTag("settings_allow_local_http")
                        )
                    }
                }
                if (selected != ProviderType.OPENAI) {
                    Text(
                        "This provider always uses a fixed HTTPS endpoint.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (error != null) {
                    NoticeCard(error!!.message, NoticeTone.ERROR, Modifier.testTag("settings_error"))
                    error!!.rawReply?.let { RawReplyCard(it) }
                }
                if (success != null) {
                    NoticeCard(success!!, NoticeTone.SUCCESS, Modifier.testTag("settings_success"))
                }
                if (busy) BusyRow("Talking to ${selected.label}…")
                Button(
                    onClick = { saveAndTest() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_save_test")
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current
                        )
                        Spacer(Modifier.width(7.dp))
                    }
                    Text("Save and test")
                }
                FilledTonalButton(
                    onClick = { useProvider() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_use_provider")
                ) { Text("Use this provider") }
                Text(
                    "Save and test stores these settings and sends one tiny test message to ${selected.label}. " +
                        "Use this provider makes it the one Story Forge writes with.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionCard(title = "Keys and privacy") {
                Text(
                    "Story Forge stores stories in a local Room database on this phone. There is no account and no app server. " +
                        "Story Forge uses the internet only for two things: checking GitHub Releases for app updates and " +
                        "downloading one, and sending story text to the AI provider you choose when you tap an AI action. " +
                        "Nothing else goes online. Manual writing never uses the network.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("settings_internet_statement")
                )
                Text(
                    "Story Forge has no on-device AI model. If you have no provider or key, AI actions show a plain warning and do nothing; " +
                        "you can still plan and write every chapter by hand.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionCard(title = "About") {
                Text(
                    "Installed: version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("settings_about_version")
                )
                OutlinedButton(
                    onClick = onOpenWhatsNew,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_whats_new")
                ) { Text("What's new") }
                Text(
                    "See what changed in each version, newest first. The list is bundled with the app and works offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionCard(title = "App updates") {
                Text(
                    "Installed: version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("settings_installed_version")
                )
                Text(
                    "Updates come from GitHub Releases. Story Forge checks its own GitHub Releases for a newer build, " +
                        "compares the build number (versionCode) with the installed one, and shows you the new version and " +
                        "what changed before you download it. Story Forge uses the internet only for the update check and " +
                        "download, and for the AI provider calls you make. One quiet check runs at app start at most once a day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onCheckForUpdates,
                    enabled = !update.checking && !update.downloading,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_check_updates")
                ) {
                    if (update.checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Checking GitHub…")
                    } else {
                        Text("Check for updates")
                    }
                }
                update.info?.let { info ->
                    Text(
                        "Version ${info.versionName} (build ${info.buildNumber}) is available",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("settings_update_available")
                    )
                    Text(
                        info.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("settings_update_notes")
                    )
                    Button(
                        onClick = {
                            when {
                                update.downloading -> Unit
                                update.downloadedPath == null -> onDownloadUpdate()
                                canInstallUpdates() -> onInstallUpdate()
                                else -> showInstallPermissionDialog = true
                            }
                        },
                        enabled = !update.downloading,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_update_action")
                    ) {
                        if (update.downloading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = LocalContentColor.current
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Downloading…")
                        } else {
                            Text(if (update.downloadedPath == null) "Download update" else "Install update")
                        }
                    }
                    Text(
                        "The APK is checked for the Story Forge package, a version that is not lower, and the same signing key " +
                            "before the installer opens. Android will open the installer. Story Forge never installs anything " +
                            "unless you tap Install update. Android may ask you to allow installs from Story Forge.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onDismissUpdate,
                        enabled = !update.downloading,
                        modifier = Modifier.testTag("settings_update_dismiss")
                    ) { Text("Dismiss this version") }
                }
                update.message?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("settings_update_message")
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showInstallPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showInstallPermissionDialog = false },
            title = { Text("Allow Story Forge to install updates") },
            text = {
                Text(
                    "Android needs your permission before Story Forge can open the update installer. This lets Story Forge " +
                        "install its own updates only. Story Forge never installs anything unless you tap Install update. " +
                        "You can turn this off again later in Android settings."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showInstallPermissionDialog = false
                        runCatching { installPermissionLauncher.launch(installSettingsIntent()) }
                    },
                    modifier = Modifier.testTag("open_install_settings")
                ) { Text("Open settings") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showInstallPermissionDialog = false },
                    modifier = Modifier.testTag("install_not_now")
                ) { Text("Not now") }
            }
        )
    }

    if (confirmRemoveKey) {
        ConfirmDialog(
            title = "Remove saved key?",
            message = "This removes the stored API key for ${selected.label}. The other settings stay. AI actions will stop working until you enter a key again.",
            confirmLabel = "Remove key",
            onConfirm = { removeSavedKey() },
            onDismiss = { confirmRemoveKey = false },
            destructive = true,
            confirmTestTag = "confirm_remove_key"
        )
    }
}
