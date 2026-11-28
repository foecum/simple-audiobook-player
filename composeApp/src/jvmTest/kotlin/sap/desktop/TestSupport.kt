package sap.desktop

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import sap.desktop.database.AppDatabase
import sap.desktop.model.Book
import sap.desktop.model.Settings
import sap.desktop.platform.ConfigStore
import sap.desktop.platform.FolderPicker
import sap.desktop.platform.LibraryStatus
import sap.desktop.platform.LibraryStatusSource
import sap.desktop.platform.RepositoryProgressSink
import sap.desktop.platform.SettingsHolder
import sap.desktop.playback.FakePlayer
import sap.desktop.playback.Player
import sap.desktop.playback.ProgressRecorder
import sap.desktop.playback.SleepTimer
import sap.desktop.ui.library.LibraryViewModel
import sap.desktop.ui.player.BookmarkViewModel
import sap.desktop.ui.player.ChapterViewModel
import sap.desktop.ui.player.PlayerViewModel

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

internal class FakeStatusSource(
    private val status: Flow<LibraryStatus> = flowOf(LibraryStatus.Synced(0)),
) : LibraryStatusSource {
    val watched = mutableListOf<String>()
    val latest = MutableStateFlow<String?>(null)

    override fun statuses(rootPath: String): Flow<LibraryStatus> {
        watched += rootPath
        latest.value = rootPath
        return status
    }
}

/** The app's view models wired to a test database, ready to show with [Content]. */
internal class AppModels(
    db: AppDatabase,
    scope: CoroutineScope,
    root: String?,
    val player: Player = FakePlayer(scope),
    val config: FakeConfigStore = FakeConfigStore(root),
    picker: FolderPicker = FakeFolderPicker(),
) {
    private val recorder =
        ProgressRecorder(player, RepositoryProgressSink(db.progress, db.books), scope)
    private val settings = SettingsHolder(config, scope)
    private val library = LibraryViewModel(db.books, config, picker, FakeStatusSource(), scope)
    private val playerModel =
        PlayerViewModel(player, db.books, db.progress, recorder, SleepTimer(player, scope), scope)
    private val bookmarks = BookmarkViewModel(db.bookmarks, player, recorder, scope)
    private val chapters = ChapterViewModel(player, recorder, settings, scope)

    init {
        recorder.start()
    }

    @Composable
    fun Content() = App(library, playerModel, bookmarks, chapters)
}
