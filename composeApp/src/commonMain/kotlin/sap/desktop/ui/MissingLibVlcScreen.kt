package sap.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.ui.logo.AppLogo

private const val APP_NAME = "Simple Audiobook Player"

/** Shown instead of the app when LibVLC cannot be loaded. */
@Composable
internal fun MissingLibVlcScreen(
    installHint: String,
    onQuit: () -> Unit,
) {
    MaterialTheme {
        Surface {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppLogo(72.dp)
                Text(
                    "VLC is required to play audiobooks",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    "$APP_NAME could not find LibVLC. Install it, then start the app again:",
                )
                SelectionContainer {
                    Text(
                        installHint,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag("installHint"),
                    )
                }
                Button(onClick = onQuit, modifier = Modifier.testTag("quit")) { Text("Quit") }
            }
        }
    }
}
