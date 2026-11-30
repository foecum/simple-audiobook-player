package sap.desktop.sync

import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.model.Progress
import sap.desktop.model.Settings

/**
 * What one device wrote in one push. [settings] carries only the synced fields; the device-local
 * ones (library folder, sync folder, device id, library view) are never sent and are meaningless
 * on arrival.
 */
public data class ChangeSet(
    val books: List<Book>,
    val progress: List<Progress>,
    val bookmarks: List<Bookmark>,
    val settings: Settings?,
    val deviceId: String,
    /** When the push was made, in the writer's unix epoch ms. Opaque to the engine. */
    val cursor: Long,
) {
    val isEmpty: Boolean get() =
        books.isEmpty() &&
            progress.isEmpty() &&
            bookmarks.isEmpty() &&
            settings == null
}

/**
 * Everything a backend returned from a pull or snapshot: one [ChangeSet] per writing device and
 * push, kept apart because an exact-tie conflict is decided by the writer's device id.
 *
 * @property cursor pass this back as `since` next time; opaque to the engine.
 */
public data class PullResult(
    val changeSets: List<ChangeSet>,
    val cursor: Long,
)

/** Where changes are exchanged between devices (AGENTS.md §6). */
public interface SyncBackend {
    /** Publishes [changes] for the other devices. */
    public suspend fun push(changes: ChangeSet): Result<Unit>

    /**
     * Changes written by other devices since [since] (a cursor from an earlier result). A backend
     * may return older changes too: merging is idempotent, so over-delivery is safe.
     */
    public suspend fun pull(since: Long): Result<PullResult>

    /** The full state, for a first sync. */
    public suspend fun snapshot(): Result<PullResult>
}

/** The synced entities changed on this device since a point in time (tombstones included). */
public data class LocalChanges(
    val books: List<Book>,
    val progress: List<Progress>,
    val bookmarks: List<Bookmark>,
)

/** This device's books, progress and bookmarks, as the engine needs them. */
public interface SyncStore {
    public suspend fun allBooks(): List<Book>

    public suspend fun book(id: String): Book?

    public suspend fun progress(bookId: String): Progress?

    public suspend fun bookmark(id: String): Bookmark?

    /** Entities with `updatedAt` after [since]. */
    public suspend fun changesSince(since: Long): LocalChanges

    /** Writes exactly as given, keeping `updatedAt` and `deleted`. The book must exist already. */
    public suspend fun saveBook(book: Book)

    public suspend fun saveProgress(progress: Progress)

    public suspend fun saveBookmark(bookmark: Bookmark)

    /** Moves [oldId]'s progress and bookmarks to [newId] (creating it) and removes [oldId]. */
    public suspend fun rekeyBook(
        oldId: String,
        newId: String,
    )
}

/** This device's settings, as the engine needs them. */
public interface SyncSettings {
    public suspend fun current(): Settings

    /** Replaces the synced fields with [remote]'s, keeping `updatedAt`; local fields stay. */
    public suspend fun applyRemote(remote: Settings)
}

/** Where the engine remembers how far it has got (device-local). */
public data class SyncState(
    /** The backend cursor to pull from next, or null before the first sync. */
    val pulledCursor: Long? = null,
    /** Local entities with `updatedAt` up to this have been pushed. */
    val pushedThrough: Long = 0,
    /**
     * Entities that came from another device and still look newer than [pushedThrough] here, as
     * `kind:id@updatedAt` keys, so they are not sent straight back.
     */
    val echoKeys: Set<String> = emptySet(),
)

public interface SyncStateStore {
    public suspend fun load(): SyncState

    public suspend fun save(state: SyncState)
}

/** The outcome of one [SyncEngine.sync]. */
public sealed interface SyncResult {
    public data class Success(
        val pulled: Int,
        val pushed: Int,
        val atMs: Long,
    ) : SyncResult

    /** The backend could not be reached or read. Nothing was lost; the next sync tries again. */
    public data class Failed(
        val message: String,
    ) : SyncResult
}
