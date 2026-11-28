package sap.desktop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import sap.desktop.model.Accent
import sap.desktop.model.Settings
import sap.desktop.model.Theme

/** True if the app should be dark under these settings and the system's own preference. */
internal fun isDark(
    theme: Theme,
    accent: Accent,
    systemDark: Boolean,
): Boolean =
    accent == Accent.GLASS ||
        when (theme) {
            Theme.DARK -> true
            Theme.LIGHT -> false
            Theme.SYSTEM -> systemDark
        }

@Composable
internal fun AppTheme(
    settings: Settings?,
    content: @Composable () -> Unit,
) {
    val accent = settings?.accent ?: Accent.PURPLE
    val dark = isDark(settings?.theme ?: Theme.SYSTEM, accent, isSystemInDarkTheme())
    MaterialTheme(colorScheme = colorSchemeFor(accent, dark), content = content)
}
