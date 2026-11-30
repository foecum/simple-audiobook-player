package sap.desktop.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import sap.desktop.model.Accent
import sap.desktop.model.Settings
import sap.desktop.model.Theme
import sap.desktop.ui.theme.lightAccent

/** Light, dark or system; the accent colour; and the cover tint. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSection(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Mode", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Theme.entries.forEach { mode ->
                FilterChip(
                    selected = settings.theme == mode,
                    onClick = { onChange { it.copy(theme = mode) } },
                    label = { Text(mode.label()) },
                    modifier = Modifier.testTag("themeMode-$mode"),
                )
            }
        }
        Text("Accent colour", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Accent.entries.forEach { accent ->
                Swatch(accent, settings.accent == accent) { onChange { it.copy(accent = accent) } }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Switch(
                checked = settings.ambientBackground,
                onCheckedChange = { checked -> onChange { it.copy(ambientBackground = checked) } },
                modifier = Modifier.testTag("themeAmbient"),
            )
            Text("Tint the window with the cover of the playing book")
        }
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
            .size(32.dp)
            .clip(CircleShape)
            .background(lightAccent(accent).primary)
            .border(if (selected) 3.dp else 1.dp, ring, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = accent.label() }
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

private fun Accent.label(): String = name.lowercase().replaceFirstChar { it.uppercase() }
