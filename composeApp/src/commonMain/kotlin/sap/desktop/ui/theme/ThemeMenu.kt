package sap.desktop.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.model.Accent
import sap.desktop.model.Settings
import sap.desktop.model.Theme

/** The palette button in the title bar and the menu it opens. */
@Composable
internal fun ThemeMenuButton(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = {
        open = true
    }, modifier = Modifier.testTag("themeMenuButton")) { Text("Theme") }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        Theme.entries.forEach { mode ->
            DropdownMenuItem(
                text = { Text(mode.label()) },
                leadingIcon = { RadioButton(selected = settings.theme == mode, onClick = null) },
                onClick = { onChange { it.copy(theme = mode) } },
                modifier = Modifier.testTag("themeMode-$mode"),
            )
        }
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Accent.entries.forEach { accent ->
                Swatch(accent, settings.accent == accent) { onChange { it.copy(accent = accent) } }
            }
        }
        DropdownMenuItem(
            text = { Text("Tint the background with the cover") },
            leadingIcon = {
                Checkbox(
                    checked = settings.ambientBackground,
                    onCheckedChange = null,
                )
            },
            onClick = { onChange { it.copy(ambientBackground = !it.ambientBackground) } },
            modifier = Modifier.testTag("themeAmbient"),
        )
    }
}

@Composable
private fun Swatch(
    accent: Accent,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ring = if (selected) colors.onSurface else colors.outlineVariant
    Row(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(lightAccent(accent).primary)
            .border(if (selected) 3.dp else 1.dp, ring, CircleShape)
            .clickable(onClick = onClick)
            .testTag("themeAccent-$accent"),
        content = {},
    )
}

private fun Theme.label(): String =
    when (this) {
        Theme.SYSTEM -> "Match system"
        Theme.LIGHT -> "Light"
        Theme.DARK -> "Dark"
    }
