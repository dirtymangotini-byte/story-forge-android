package com.mangotini.storyforge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mangotini.storyforge.BuildConfig
import com.mangotini.storyforge.core.Changelog

/**
 * Offline "What's new" screen. It lists every version, newest first, with the current build's
 * version marked, and reads its text only from the bundled [Changelog] source (no network).
 */
@Composable
fun WhatsNewScreen(onBack: () -> Unit) {
    val currentVersion = BuildConfig.VERSION_NAME
    val releases = Changelog.releases

    Scaffold(
        topBar = {
            ForgeTopBar(
                title = "What's new",
                subtitle = "Bundled with the app · works offline",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("whats_new_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "What changed in each version, newest first. This screen reads only text bundled with the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("whats_new_offline")
                )
            }
            itemsIndexed(releases, key = { _, release -> release.version }) { index, release ->
                val isCurrent = Changelog.isCurrent(release.version) && release.version == currentVersion
                SectionCard(
                    title = "Version ${release.version}",
                    modifier = Modifier
                        .testTag("whats_new_version_$index")
                        .semantics(mergeDescendants = true) {},
                    action = {
                        if (isCurrent) {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.testTag("whats_new_current_$index")
                            ) {
                                Text(
                                    "Current version",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                ) {
                    release.changes.forEach { change ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                change,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
