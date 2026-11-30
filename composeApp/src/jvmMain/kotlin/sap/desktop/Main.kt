package sap.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.aakira.napier.DebugAntilog
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import sap.desktop.database.AppDatabase
import sap.desktop.di.appModule
import sap.desktop.platform.SyncService
import sap.desktop.platform.WindowClass
import sap.desktop.playback.LibVlc
import sap.desktop.playback.Player
import sap.desktop.playback.ProgressRecorder
import sap.desktop.playback.VlcPeakAnalyzer
import sap.desktop.ui.MissingLibVlcScreen
import sap.desktop.ui.logo.LogoPainter
import sap.desktop.ui.main.AppViewModels
import sap.desktop.ui.player.PlayerViewModel
import java.awt.Dimension
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Paths

private const val OS_RELEASE = "/etc/os-release"
private const val WINDOW_WIDTH = 1200
private const val WINDOW_HEIGHT = 760
private const val MIN_WIDTH = 360
private const val MIN_HEIGHT = 560

fun main() {
    Napier.base(DebugAntilog())
    WindowClass.set()
    if (LibVlc.isAvailable()) runApp() else showMissingLibVlc()
}

private fun showMissingLibVlc() {
    val osRelease =
        try {
            Files.readString(Paths.get(OS_RELEASE))
        } catch (e: IOException) {
            Napier.d("No $OS_RELEASE to read", e)
            null
        }
    val hint = LibVlc.installHint(osRelease, System.getProperty("os.name"))
    Napier.e("LibVLC not found. $hint")
    application {
        Window(onCloseRequest = ::exitApplication, title = APP_TITLE, icon = LogoPainter()) {
            MissingLibVlcScreen(installHint = hint, onQuit = ::exitApplication)
        }
    }
}

private fun runApp() {
    val koin = startKoin { modules(appModule) }.koin
    val recorder = koin.get<ProgressRecorder>().also { it.start() }
    koin.get<PlayerViewModel>().restoreLastListened()
    val sync = koin.get<SyncService>().also { it.start() }
    application {
        Window(
            onCloseRequest = {
                // Save the position before the database closes; quitting must not lose progress.
                koin.get<CoroutineScope>().launch {
                    koin.get<Player>().pause()
                    recorder.flush()
                    // Send the final positions to the sync folder; gives up quickly if it is away.
                    sync.syncOnQuit()
                    recorder.stop()
                    koin.get<Player>().close()
                    koin.get<VlcPeakAnalyzer>().close()
                    koin.get<AppDatabase>().close()
                    exitApplication()
                }
            },
            title = APP_TITLE,
            icon = LogoPainter(),
            state = rememberWindowState(size = DpSize(WINDOW_WIDTH.dp, WINDOW_HEIGHT.dp)),
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(MIN_WIDTH, MIN_HEIGHT) }
            App(koin.get<AppViewModels>())
        }
    }
}
