package voice.desktop.database

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import voice.desktop.db.VoiceDatabase
import voice.desktop.model.Book
import voice.desktop.model.Chapter

/**
 * Books and their chapters. Every local write stamps `updated_at` from the [Clock] inside
 * the SQL statement; callers cannot supply it. Only [merge] keeps a supplied timestamp.
 */
public class BookRepository internal constructor(
    private val db: VoiceDatabase,
    private val clock: Clock,
    private val io: CoroutineDispatcher,
) {
    private val queries get() = db.bookQueries

    /** Live (non-deleted) books, sorted by title. */
    public fun observeActive(): Flow<List<Book>> =
        queries
            .selectActive()
            .asFlow()
            .mapToList(io)
            .map { rows -> rows.map { it.toModel() } }

    /** Returns the book even if it is a tombstone. */
    public suspend fun get(id: String): Book? =
        withContext(io) {
            queries.selectById(id).executeAsOneOrNull()?.toModel()
        }

    /** Inserts or updates a book and marks it live. `book.updatedAt` and `deleted` are ignored. */
    public suspend fun upsert(book: Book): Unit =
        withContext(io) {
            queries.upsert(
                id = book.id,
                folderPath = book.folderPath,
                title = book.title,
                author = book.author,
                coverPath = book.coverPath,
                durationMs = book.durationMs,
                addedAt = book.addedAt,
                completed = book.completed.toDb(),
                now = clock.nowMs(),
            )
        }

    public suspend fun setCompleted(
        id: String,
        completed: Boolean,
    ): Unit =
        withContext(io) {
            queries.setCompleted(completed.toDb(), clock.nowMs(), id)
        }

    /** Marks the book as a tombstone so other devices remove it too. */
    public suspend fun softDelete(id: String): Unit =
        withContext(io) {
            queries.softDelete(clock.nowMs(), id)
        }

    /** All books (including tombstones) changed after [since]. For sync. */
    public suspend fun changedSince(since: Long): List<Book> =
        withContext(io) {
            queries.selectChangedSince(since).executeAsList().map { it.toModel() }
        }

    /** Sync-only: writes [book] exactly as given, keeping its `updatedAt` and `deleted`. */
    public suspend fun merge(book: Book): Unit =
        withContext(io) {
            queries.merge(
                id = book.id,
                folderPath = book.folderPath,
                title = book.title,
                author = book.author,
                coverPath = book.coverPath,
                durationMs = book.durationMs,
                addedAt = book.addedAt,
                completed = book.completed.toDb(),
                updatedAt = book.updatedAt,
                deleted = book.deleted.toDb(),
            )
        }

    /**
     * Hard-deletes tombstones older than [olderThanMs], cascading to their progress,
     * bookmarks and chapters. Only call once every device has seen the tombstone.
     */
    public suspend fun purgeTombstones(olderThanMs: Long): Unit =
        withContext(io) {
            queries.purgeTombstones(olderThanMs)
        }

    public suspend fun chapters(bookId: String): List<Chapter> =
        withContext(io) {
            db.chapterQueries
                .selectForBook(bookId)
                .executeAsList()
                .map { it.toModel() }
        }

    /** Replaces all chapters of [bookId] atomically. */
    public suspend fun replaceChapters(
        bookId: String,
        chapters: List<Chapter>,
    ): Unit =
        withContext(io) {
            db.transaction {
                db.chapterQueries.deleteForBook(bookId)
                chapters.forEach { db.chapterQueries.insert(bookId, it.title, it.startMs) }
            }
        }
}
