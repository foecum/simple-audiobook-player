package sap.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.github.aakira.napier.DebugAntilog
import io.github.aakira.napier.Napier
import org.koin.core.context.startKoin
import sap.desktop.database.AppDatabase
import sap.desktop.di.appModule
import sap.desktop.playback.Player
import sap.desktop.ui.library.LibraryViewModel
import sap.desktop.ui.player.PlayerViewModel

fun main() {
    Napier.base(DebugAntilog())
    val koin = startKoin { modules(appModule) }.koin
    application {
        Window(
            onCloseRequest = {
                koin.get<Player>().close()
                koin.get<AppDatabase>().close()
                exitApplication()
            },
            title = APP_TITLE,
        ) {
            App(library = koin.get<LibraryViewModel>(), player = koin.get<PlayerViewModel>())
        }
    }
}
