package sap.desktop.ui.settings

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.model.LibraryView
import sap.desktop.model.Settings
import sap.desktop.platform.SyncStatus
import sap.desktop.ui.library.LibraryUiState
import sap.desktop.ui.library.statusText
import sap.desktop.ui.logo.AppLogo

/** The app's version, as shown in About. Kept equal to the packaged version by a test. */
internal const val APP_VERSION = "0.1.1"

private val PAGE_MAX_WIDTH = 640.dp
private val LOGO_SIZE = 64.dp
private const val SHARED = "Shared with your other devices"
private const val THIS_DEVICE = "This device only"

/** What the settings page needs from the app. */
internal class SettingsActions(
    val onBack: () -> Unit,
    val onChooseFolder: () -> Unit,
    /** Changes a shared setting: `updatedAt` is bumped so it syncs. */
    val onChange: ((Settings) -> Settings) -> Unit,
    /** Changes a setting of this device only: nothing is synced. */
    val onChangeLocal: ((Settings) -> Settings) -> Unit,
    val sync: SyncActions,
)

/** What the Sync section can ask of the app. */
internal class SyncActions(
    val onSetEnabled: (Boolean) -> Unit,
    val onChooseFolder: () -> Unit,
    val onSyncNow: () -> Unit,
)

/**
 * The settings page, over the whole window: the library folder, appearance, and About. Escape or
 * the back button returns to the player.
 */
@Composable
internal fun SettingsScreen(
    settings: Settings?,
    library: LibraryUiState,
    syncStatus: SyncStatus,
    actions: SettingsActions,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("settingsPage")
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    val escape = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                    if (escape) actions.onBack()
                    escape
                },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(
                        max = PAGE_MAX_WIDTH,
                    ).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = actions.onBack,
                        modifier = Modifier.testTag("settingsBack"),
                    ) { Text("‹ Back") }
                    Text("Settings", style = MaterialTheme.typography.headlineSmall)
                }
                Section("Library", THIS_DEVICE) {
                    LibrarySection(library, settings, actions.onChooseFolder, actions.onChangeLocal)
                }
                if (settings != null) {
                    Section("Appearance", SHARED) { AppearanceSection(settings, actions.onChange) }
                    Section("Playback", SHARED) { PlaybackSection(settings, actions.onChange) }
                    Section("Sync", THIS_DEVICE) { SyncSection(settings, syncStatus, actions.sync) }
                    Section("This device", THIS_DEVICE) { DeviceSection(settings.deviceId) }
                }
                Section("About", "") { AboutSection() }
            }
        }
    }
}

@Composable
private fun Section(
    title: String,
    scope: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (scope.isNotEmpty()) {
                    Text(
                        scope,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("scope-$title"),
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun LibrarySection(
    library: LibraryUiState,
    settings: Settings?,
    onChooseFolder: () -> Unit,
    onChangeLocal: ((Settings) -> Settings) -> Unit,
) {
    Text("Audiobook folder", style = MaterialTheme.typography.labelLarge)
    SelectionContainer {
        Text(
            library.rootPath ?: "No folder chosen yet",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("libraryPath"),
        )
    }
    Text(
        statusText(library.status),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("libraryStatus"),
    )
    Button(onClick = onChooseFolder, modifier = Modifier.testTag("changeFolder")) {
        Text(if (library.rootPath == null) "Choose folder…" else "Change folder…")
    }
    if (settings != null) {
        Text("Show books as", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryView.entries.forEach { view ->
                FilterChip(
                    selected = settings.libraryView == view,
                    onClick = { onChangeLocal { it.copy(libraryView = view) } },
                    label = { Text(if (view == LibraryView.THUMBNAILS) "Thumbnails" else "List") },
                    modifier = Modifier.testTag("libraryView-$view"),
                )
            }
        }
    }
}

@Composable
private fun AboutSection() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppLogo(LOGO_SIZE, Modifier.testTag("aboutLogo"))
        Column {
            Text("Simple Audiobook Player", style = MaterialTheme.typography.titleSmall)
            Text("Version $APP_VERSION", modifier = Modifier.testTag("appVersion"))
            Text(
                "Plays your own audiobooks. No accounts, no ads, no tracking.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
