package sap.desktop.sync

import sap.desktop.database.AppDatabase
import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.model.Progress

/** A [SyncStore] over the app's database. */
public class DatabaseSyncStore(
    private val db: AppDatabase,
    /** Told the `updatedAt` of every entity taken from another device (see [HybridClock]). */
    private val onSeen: (Long) -> Unit = {},
    /** Told when a local book is renamed to another device's id, before the old row is removed. */
    private val onRekeyed: suspend (oldId: String, newId: String) -> Unit = { _, _ -> },
) : SyncStore {
    /** The newest `updatedAt` of anything stored here, or 0. One query, nothing loaded. */
    public suspend fun newestStamp(): Long = db.newestStamp()

    override suspend fun allBooks(): List<Book> = db.books.all()

    override suspend fun book(id: String): Book? = db.books.get(id)

    override suspend fun progress(bookId: String): Progress? = db.progress.get(bookId)

    override suspend fun bookmark(id: String): Bookmark? = db.bookmarks.get(id)

    override suspend fun changesSince(since: Long): LocalChanges =
        LocalChanges(
            db.books.changedSince(since),
            db.progress.changedSince(since),
            db.bookmarks.changedSince(since),
        )

    override suspend fun saveBook(book: Book) {
        db.books.merge(book)
        onSeen(book.updatedAt)
    }

    override suspend fun saveProgress(progress: Progress) {
        db.progress.merge(progress)
        onSeen(progress.updatedAt)
    }

    override suspend fun saveBookmark(bookmark: Bookmark) {
        db.bookmarks.merge(bookmark)
        onSeen(bookmark.updatedAt)
    }

    override suspend fun rekeyBook(
        oldId: String,
        newId: String,
    ) {
        val old = db.books.get(oldId) ?: return
        if (db.books.get(newId) == null) db.books.merge(old.copy(id = newId))
        db.progress.get(oldId)?.let { moved ->
            // If both ids have a position, the usual rule decides, so nobody is rewound.
            val kept =
                SyncMerge.progress(
                    db.progress.get(newId),
                    moved.copy(bookId = newId),
                    "",
                    "",
                )
            kept?.let { db.progress.merge(it) }
        }
        db.bookmarks.allForBook(oldId).forEach { db.bookmarks.merge(it.copy(bookId = newId)) }
        // Before the old row goes: the open book must stop using the old id first.
        onRekeyed(oldId, newId)
        db.books.removeMerged(oldId)
    }
}
