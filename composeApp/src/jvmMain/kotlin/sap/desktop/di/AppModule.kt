package sap.desktop.di

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import org.koin.dsl.module
import sap.desktop.database.AppDatabase
import sap.desktop.database.DatabaseFactory
import sap.desktop.database.DatabaseFile
import sap.desktop.library.BookFiles
import sap.desktop.library.FileSeenBooks
import sap.desktop.library.LibraryScanner
import sap.desktop.library.LibraryService
import sap.desktop.library.LibraryWatcher
import sap.desktop.platform.AppPaths
import sap.desktop.platform.ConfigStore
import sap.desktop.platform.ConfiguredSyncBackend
import sap.desktop.platform.FolderPicker
import sap.desktop.platform.HolderSyncSettings
import sap.desktop.platform.JsonConfigStore
import sap.desktop.platform.JsonSyncStateStore
import sap.desktop.platform.LibraryArtStore
import sap.desktop.platform.LibraryBookSource
import sap.desktop.platform.LibraryStatusSource
import sap.desktop.platform.RepositoryProgressSink
import sap.desktop.platform.SettingsHolder
import sap.desktop.platform.SwingFolderPicker
import sap.desktop.platform.SwingImagePicker
import sap.desktop.platform.SyncHooks
import sap.desktop.platform.SyncService
import sap.desktop.platform.WatcherStatusSource
import sap.desktop.playback.BookSource
import sap.desktop.playback.ChapterProbe
import sap.desktop.playback.FileWaveformCache
import sap.desktop.playback.PeakAnalyzer
import sap.desktop.playback.PlaybackSettings
import sap.desktop.playback.Player
import sap.desktop.playback.ProgressRecorder
import sap.desktop.playback.ProgressSink
import sap.desktop.playback.SleepTimer
import sap.desktop.playback.TimelinePlayer
import sap.desktop.playback.VlcChapterProbe
import sap.desktop.playback.VlcEngine
import sap.desktop.playback.VlcPeakAnalyzer
import sap.desktop.playback.WaveformCache
import sap.desktop.playback.WaveformService
import sap.desktop.sync.DatabaseSyncStore
import sap.desktop.sync.HybridClock
import sap.desktop.sync.SyncEngine
import sap.desktop.ui.art.ArtStore
import sap.desktop.ui.art.ArtViewModel
import sap.desktop.ui.art.ImagePicker
import sap.desktop.ui.library.LibraryViewModel
import sap.desktop.ui.main.AppViewModels
import sap.desktop.ui.player.AudioViewModel
import sap.desktop.ui.player.BookmarkViewModel
import sap.desktop.ui.player.ChapterViewModel
import sap.desktop.ui.player.PlayerViewModel
import sap.desktop.ui.waveform.WaveformViewModel

private const val SETTINGS_FILE = "settings.json"
private const val SYNC_STATE_FILE = "sync-state.json"
private const val SEEN_BOOKS_FILE = "seen-books.txt"
private const val COVERS_DIR = "covers"
private const val WAVEFORMS_DIR = "waveforms"

internal val appModule =
    module {
        single {
            CoroutineScope(
                SupervisorJob() +
                    Dispatchers.Main +
                    CoroutineExceptionHandler {
                        _,
                        e,
                        ->
                        Napier.e("Unhandled error in app scope", e)
                    },
            )
        }
        single { HybridClock() }
        single {
            DatabaseFactory.open(
                AppPaths.dataDir().resolve(DatabaseFile.NAME),
                get<HybridClock>(),
            )
        }
        single { get<AppDatabase>().books }
        single { get<AppDatabase>().progress }
        single { get<AppDatabase>().bookmarks }
        single<ConfigStore> { JsonConfigStore(AppPaths.configDir().resolve(SETTINGS_FILE)) }
        single<FolderPicker> { SwingFolderPicker() }
        single {
            LibraryService(
                LibraryScanner(),
                get(),
                get<HybridClock>(),
                seenBooks = FileSeenBooks(AppPaths.dataDir().resolve(SEEN_BOOKS_FILE)),
            )
        }
        single<LibraryStatusSource> { WatcherStatusSource(LibraryWatcher(get<LibraryService>())) }
        single<BookSource> { LibraryBookSource(get(), BookFiles()) }
        single { SettingsHolder(get(), get(), get<HybridClock>()) }
        single { JsonSyncStateStore(AppPaths.configDir().resolve(SYNC_STATE_FILE)) }
        single {
            val clock = get<HybridClock>()
            val playerModel = lazy { get<PlayerViewModel>() }
            val store =
                DatabaseSyncStore(get(), clock::observe) { old, new ->
                    playerModel.value.onBookRekeyed(old, new)
                }
            val engine =
                SyncEngine(
                    store,
                    HolderSyncSettings(get(), clock::observe),
                    ConfiguredSyncBackend(get()),
                    get<JsonSyncStateStore>(),
                ) { clock.nowMs() }
            SyncService(
                { engine.sync() },
                get(),
                get(),
                get(),
                SyncHooks(
                    seedClock = { clock.observe(store.newestStamp()) },
                    bindTo = { get<JsonSyncStateStore>().bindTo(it) },
                ),
            )
        }
        single<ChapterProbe> { VlcChapterProbe() }
        single<Player> {
            val settings = get<SettingsHolder>()
            val waveformLater = lazy { get<WaveformViewModel>() }
            TimelinePlayer(
                engine = VlcEngine("--no-video"),
                source = get(),
                scope = get(),
                settings =
                    PlaybackSettings(
                        autoRewind = settings::autoRewind,
                        stopAtChapterEnd = settings::stopAtChapterEnd,
                        skipSilence = settings::skipSilence,
                        // Looked up when needed: the waveform view model depends on the player.
                        waveform = { waveformLater.value.state.value.waveform },
                    ),
                chapterProbe = get(),
            )
        }
        single { SleepTimer(get(), get()) }
        single<ProgressSink> { RepositoryProgressSink(get(), get()) }
        single { ProgressRecorder(get(), get(), get()) }
        single { LibraryViewModel(get(), get(), get(), get(), get(), get()) }
        single { PlayerViewModel(get(), get(), get(), get(), get(), get(), get()) }
        single { BookmarkViewModel(get(), get(), get(), get()) }
        single { ChapterViewModel(get(), get(), get(), get()) }
        single<ArtStore> { LibraryArtStore(get(), AppPaths.dataDir().resolve(COVERS_DIR)) }
        single<ImagePicker> { SwingImagePicker() }
        single { ArtViewModel(get(), get(), get()) }
        single { VlcPeakAnalyzer() }
        single<PeakAnalyzer> { get<VlcPeakAnalyzer>() }
        single<WaveformCache> { FileWaveformCache(AppPaths.dataDir().resolve(WAVEFORMS_DIR)) }
        single {
            WaveformService(
                get(),
                get(),
                get(),
                CoroutineScope(
                    SupervisorJob() + Dispatchers.Default,
                ),
            )
        }
        single { WaveformViewModel(get<PlayerViewModel>().state.map { it.book }, get(), get()) }
        single { AudioViewModel(get(), get(), get(), get()) }
        single { AppViewModels(get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    }
