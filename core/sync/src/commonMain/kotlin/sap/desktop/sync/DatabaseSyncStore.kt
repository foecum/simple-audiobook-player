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
) : SyncStore {
    /** The newest `updatedAt` of anything stored here, or 0. */
    public suspend fun newestStamp(): Long =
        changesSince(0).let { all ->
            listOf(
                all.books.maxOfOrNull { it.updatedAt },
                all.progress.maxOfOrNull { it.updatedAt },
                all.bookmarks.maxOfOrNull { it.updatedAt },
            ).filterNotNull().maxOrNull() ?: 0L
        }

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
        db.progress.get(oldId)?.let {
            if (db.progress.get(newId) ==
                null
            ) {
                db.progress.merge(it.copy(bookId = newId))
            }
        }
        db.bookmarks.allForBook(oldId).forEach { db.bookmarks.merge(it.copy(bookId = newId)) }
        db.books.removeMerged(oldId)
    }
}
