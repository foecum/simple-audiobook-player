package sap.desktop.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** This device's id, read-only: it names the device in sync and must never change. */
@Composable
internal fun DeviceSection(deviceId: String) {
    Column {
        Text("Device id", style = MaterialTheme.typography.labelLarge)
        SelectionContainer {
            Text(deviceId, modifier = Modifier.testTag("deviceId"))
        }
        Text(
            "Made once on this device. Sync uses it to tell your devices apart; it appears in " +
                "the names of the files this device writes to the sync folder.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
