package sap.desktop.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.model.Settings
import sap.desktop.model.SyncBackendType
import sap.desktop.platform.SyncStatus

/** Off or a shared folder, which folder, how the last sync went, and "Sync now". */
@Composable
internal fun SyncSection(
    settings: Settings,
    status: SyncStatus,
    actions: SyncActions,
) {
    val on = settings.syncBackend == SyncBackendType.FILE && settings.syncPath != null
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !on,
            onClick = { actions.onSetEnabled(false) },
            label = { Text("Off") },
            modifier = Modifier.testTag("syncOff"),
        )
        FilterChip(
            selected = on,
            onClick = { actions.onSetEnabled(true) },
            label = { Text("Shared folder") },
            modifier = Modifier.testTag("syncFolderOn"),
        )
    }
    Text(
        "Keeps your listening positions, bookmarks and settings the same on every device " +
            "that uses this folder (Dropbox, Nextcloud, Syncthing, a USB stick…). " +
            "Your audiobooks and covers are not copied.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (on) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Sync folder", style = MaterialTheme.typography.labelLarge)
            SelectionContainer {
                Text(
                    settings.syncPath.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.testTag("syncPath"),
                )
            }
            Text(
                syncStatusText(status),
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (status is SyncStatus.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.testTag("syncStatus"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = actions.onSyncNow, modifier = Modifier.testTag("syncNow")) {
                Text("Sync now")
            }
            OutlinedButton(
                onClick = actions.onChooseFolder,
                modifier = Modifier.testTag("syncChangeFolder"),
            ) { Text("Change folder…") }
        }
    }
}
