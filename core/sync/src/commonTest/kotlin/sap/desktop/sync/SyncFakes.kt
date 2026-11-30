package sap.desktop.sync

import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.model.Progress
import sap.desktop.model.Settings

@Suppress("LongParameterList")
fun book(
    id: String,
    folder: String = "folder-$id",
    at: Long = 100,
    title: String = "Title $id",
    deleted: Boolean = false,
    completed: Boolean = false,
) = Book(id, folder, title, "Author", null, 1_000, 1, completed, at, deleted)

fun progress(
    bookId: String,
    pos: Long,
    at: Long,
    speed: Float = 1f,
) = Progress(bookId, pos, speed, at)

fun bookmark(
    id: String,
    bookId: String,
    pos: Long = 10,
    at: Long = 100,
    deleted: Boolean = false,
) = Bookmark(id, bookId, pos, null, 1, at, deleted)

fun settingsOf(
    device: String,
    at: Long = 0,
) = Settings.default(device, at)

/** A device's books, progress and bookmarks held in memory. */
class FakeStore : SyncStore {
    val books = mutableMapOf<String, Book>()
    val progressRows = mutableMapOf<String, Progress>()
    val bookmarks = mutableMapOf<String, Bookmark>()
    val rekeys = mutableListOf<Pair<String, String>>()

    override suspend fun allBooks() = books.values.toList()

    override suspend fun book(id: String) = books[id]

    override suspend fun progress(bookId: String) = progressRows[bookId]

    override suspend fun bookmark(id: String) = bookmarks[id]

    override suspend fun changesSince(since: Long) =
        LocalChanges(
            books.values.filter { it.updatedAt > since },
            progressRows.values.filter { it.updatedAt > since },
            bookmarks.values.filter { it.updatedAt > since },
        )

    override suspend fun saveBook(book: Book) {
        books[book.id] = book
    }

    override suspend fun saveProgress(progress: Progress) {
        progressRows[progress.bookId] = progress
    }

    override suspend fun saveBookmark(bookmark: Bookmark) {
        bookmarks[bookmark.id] = bookmark
    }

    override suspend fun rekeyBook(
        oldId: String,
        newId: String,
    ) {
        rekeys += oldId to newId
        val old = books.remove(oldId) ?: return
        if (newId !in books) books[newId] = old.copy(id = newId)
        progressRows.remove(oldId)?.let {
            if (newId !in
                progressRows
            ) {
                progressRows[newId] = it.copy(bookId = newId)
            }
        }
        bookmarks.entries.filter { it.value.bookId == oldId }.forEach {
            bookmarks[it.key] =
                it.value.copy(bookId = newId)
        }
    }

    /** Everything, for comparing two devices. */
    fun snapshot() = Triple(books.toMap(), progressRows.toMap(), bookmarks.toMap())
}

class FakeSettings(
    var value: Settings,
) : SyncSettings {
    override suspend fun current() = value

    override suspend fun applyRemote(remote: Settings) {
        value = SyncMerge.withSyncedFields(value, remote)
    }
}

class MemoryStateStore : SyncStateStore {
    var state = SyncState()

    override suspend fun load() = state

    override suspend fun save(state: SyncState) {
        this.state = state
    }
}

/** A backend that keeps change sets in a list; the cursor is how many it has seen. */
class FakeBackend : SyncBackend {
    val sets = mutableListOf<ChangeSet>()
    val pulls = mutableListOf<Long>()
    var snapshots = 0
    var failPull: String? = null
    var failPush: String? = null
    var pushCalls = 0

    override suspend fun push(changes: ChangeSet): Result<Unit> {
        pushCalls++
        failPush?.let { return Result.failure(IllegalStateException(it)) }
        sets += changes
        return Result.success(Unit)
    }

    override suspend fun pull(since: Long): Result<PullResult> {
        pulls += since
        failPull?.let { return Result.failure(IllegalStateException(it)) }
        return Result.success(PullResult(sets.drop(since.toInt()), sets.size.toLong()))
    }

    override suspend fun snapshot(): Result<PullResult> {
        snapshots++
        failPull?.let { return Result.failure(IllegalStateException(it)) }
        return Result.success(PullResult(sets.toList(), sets.size.toLong()))
    }
}

/** One device: its data, settings, sync state and an engine on a shared backend. */
class Device(
    val id: String,
    backend: SyncBackend,
    var clock: Long = 1_000,
    settingsAt: Long = 0,
) {
    val store = FakeStore()
    val settings = FakeSettings(settingsOf(id, settingsAt))
    val state = MemoryStateStore()
    val engine = SyncEngine(store, settings, backend, state) { clock }

    suspend fun sync() = engine.sync()
}
