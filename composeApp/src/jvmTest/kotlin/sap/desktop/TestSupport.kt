package sap.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import sap.desktop.database.AppDatabase
import sap.desktop.model.Book
import sap.desktop.model.Settings
import sap.desktop.platform.ConfigStore
import sap.desktop.platform.FolderPicker
import sap.desktop.platform.LibraryStatus
import sap.desktop.platform.LibraryStatusSource
import sap.desktop.platform.RepositoryProgressSink
import sap.desktop.platform.SettingsHolder
import sap.desktop.platform.SyncHooks
import sap.desktop.platform.SyncService
import sap.desktop.platform.Syncer
import sap.desktop.playback.AudioFile
import sap.desktop.playback.FakePlayer
import sap.desktop.playback.PeakAnalyzer
import sap.desktop.playback.Player
import sap.desktop.playback.ProgressRecorder
import sap.desktop.playback.SleepTimer
import sap.desktop.playback.Waveform
import sap.desktop.playback.WaveformCache
import sap.desktop.playback.WaveformService
import sap.desktop.sync.SyncResult
import sap.desktop.ui.art.ArtException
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

fun testBook(
    id: String,
    title: String = "Title $id",
    author: String? = "Author",
    durationMs: Long? = 60_000,
) = Book(id, "folder/$id", title, author, null, durationMs, 1, false, 1)

internal class FakeConfigStore(
    root: String? = null,
) : ConfigStore {
    var settings: Settings = Settings.default("device", 0).copy(libraryRootPath = root)

    override suspend fun load(): Settings = settings

    override suspend fun save(settings: Settings) {
        this.settings = settings
    }
}

internal class FakeFolderPicker(
    var answer: String? = null,
) : FolderPicker {
    var startedAt: String? = null

    override suspend fun pick(startAt: String?): String? {
        startedAt = startAt
        return answer
    }
}

internal class FakeImagePicker(
    var answer: String? = null,
) : ImagePicker {
    override suspend fun pick(startAt: String?): String? = answer
}

internal class FakeStatusSource(
    initial: LibraryStatus = LibraryStatus.Synced(0),
) : LibraryStatusSource {
    val watched = mutableListOf<String>()

    /** What the watcher reports; change it to simulate the folder going away. */
    val current = MutableStateFlow(initial)

    override fun statuses(rootPath: String): Flow<LibraryStatus> {
        watched += rootPath
        return current
    }
}

/** An art store that serves whatever bitmaps a test puts in [images]. */
internal class FakeArtStore : ArtStore {
    private val mutableVersion = MutableStateFlow(0)
    override val version: StateFlow<Int> = mutableVersion
    val images = mutableMapOf<String, ImageBitmap>()
    val custom = mutableMapOf<String, String>()

    /** Makes screens ask for their art again. */
    fun refresh() {
        mutableVersion.value += 1
    }

    var failWith: ArtException? = null

    override suspend fun load(
        book: Book,
        maxPx: Int,
    ): ImageBitmap? = images[book.id]

    override suspend fun setCustomArt(
        bookId: String,
        sourcePath: String,
    ) {
        failWith?.let { throw it }
        custom[bookId] = sourcePath
        mutableVersion.value += 1
    }

    override suspend fun clearCustomArt(bookId: String) {
        custom.remove(bookId)
        mutableVersion.value += 1
    }
}

/** An analyser that returns [result], optionally only once [gate] is opened. */
internal class FakePeakAnalyzer : PeakAnalyzer {
    var result: Waveform? = Waveform(ByteArray(300) { ((it * 7) % 200 + 30).toByte() })
    var gate: CompletableDeferred<Unit>? = null
    val calls = mutableListOf<List<AudioFile>>()

    override suspend fun analyze(files: List<AudioFile>): Waveform? {
        calls += files
        gate?.await()
        return result
    }
}

internal class MemoryWaveformCache : WaveformCache {
    val saved = mutableMapOf<String, Waveform>()

    override suspend fun load(
        bookId: String,
        files: List<AudioFile>,
    ): Waveform? = saved[bookId]

    override suspend fun save(
        bookId: String,
        files: List<AudioFile>,
        waveform: Waveform,
    ) {
        saved[bookId] = waveform
    }
}

/** The app's view models wired to a test database, ready to show with [Content]. */
@Suppress("LongParameterList")
internal class AppModels(
    db: AppDatabase,
    scope: CoroutineScope,
    root: String?,
    val player: Player = FakePlayer(scope),
    val config: FakeConfigStore = FakeConfigStore(root),
    val art: FakeArtStore = FakeArtStore(),
    val folderPicker: FakeFolderPicker = FakeFolderPicker(),
    val imagePicker: FakeImagePicker = FakeImagePicker(),
    val analyzer: FakePeakAnalyzer = FakePeakAnalyzer(),
    val status: FakeStatusSource = FakeStatusSource(),
) {
    val settings = SettingsHolder(config, scope)
    val library =
        LibraryViewModel(db.books, db.progress, settings, folderPicker, status, scope)
    private val recorder =
        ProgressRecorder(player, RepositoryProgressSink(db.progress, db.books), scope)
    val playerModel =
        PlayerViewModel(
            player,
            db.books,
            db.progress,
            recorder,
            SleepTimer(player, scope),
            settings,
            scope,
        )
    val audio = AudioViewModel(player, recorder, settings, scope)
    val syncer = FakeSyncer()
    val syncFolderPicker = FakeFolderPicker()
    val sync =
        SyncService(
            syncer,
            settings,
            syncFolderPicker,
            scope,
            SyncHooks({}, { syncer.boundTo += it }),
            intervalMs = Long.MAX_VALUE / 4,
        )
    private val all =
        AppViewModels(
            library,
            playerModel,
            BookmarkViewModel(db.bookmarks, player, recorder, scope),
            ChapterViewModel(player, recorder, settings, scope),
            settings,
            ArtViewModel(art, imagePicker, scope),
            WaveformViewModel(
                playerModel.state.map { it.book },
                WaveformService(
                    { listOf(AudioFile("/books/${it.id}.mp3", it.durationMs ?: 0)) },
                    analyzer,
                    MemoryWaveformCache(),
                    scope,
                ),
                scope,
            ),
            audio,
            sync,
        )

    init {
        recorder.start()
    }

    @Composable
    fun Content() = App(all)
}

/** A sync that records how often it ran and answers as told. */
internal class FakeSyncer : Syncer {
    var runs = 0
    var result: SyncResult = SyncResult.Success(0, 0, 1)
    val boundTo = mutableListOf<String>()

    override suspend fun sync(): SyncResult {
        runs++
        return result
    }
}
