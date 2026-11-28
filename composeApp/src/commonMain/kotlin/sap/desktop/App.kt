package sap.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import sap.desktop.ui.main.AppViewModels
import sap.desktop.ui.main.MainScreen
import sap.desktop.ui.theme.AppTheme

internal const val APP_TITLE: String = "Simple Audiobook Player"

@Composable
internal fun App(app: AppViewModels) {
    val settings by app.settings.settings.collectAsState()
    AppTheme(settings) { MainScreen(app) }
}
