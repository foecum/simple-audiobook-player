package sap.desktop.ui.main

import sap.desktop.platform.SettingsHolder
import sap.desktop.platform.SyncService
import sap.desktop.ui.art.ArtViewModel
import sap.desktop.ui.library.LibraryViewModel
import sap.desktop.ui.player.AudioViewModel
import sap.desktop.ui.player.BookmarkViewModel
import sap.desktop.ui.player.ChapterViewModel
import sap.desktop.ui.player.PlayerViewModel
import sap.desktop.ui.waveform.WaveformViewModel

/** Everything the main screen shows, bundled so it can be passed around as one thing. */
@Suppress("LongParameterList") // A bundle of the screens' view models, not logic.
internal class AppViewModels(
    val library: LibraryViewModel,
    val player: PlayerViewModel,
    val bookmarks: BookmarkViewModel,
    val chapters: ChapterViewModel,
    val settings: SettingsHolder,
    val artChooser: ArtViewModel,
    val waveform: WaveformViewModel,
    val audio: AudioViewModel,
    val sync: SyncService,
) {
    val art get() = artChooser.store
}
