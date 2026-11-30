package sap.desktop.database

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import sap.desktop.db.SapDatabase
import sap.desktop.model.Bookmark

/** Bookmarks with soft deletes. Local writes stamp `updated_at`; only [merge] keeps one. */
public class BookmarkRepository internal constructor(
    private val db: SapDatabase,
    private val clock: Clock,
    private val io: CoroutineDispatcher,
) {
    /** Live bookmarks of [bookId], ordered by position. */
    public fun observeForBook(bookId: String): Flow<List<Bookmark>> =
        db.bookmarkQueries
            .selectActiveForBook(bookId)
            .asFlow()
            .mapToList(io)
            .map { rows -> rows.map { it.toModel() } }

    /** Every bookmark of [bookId], including tombstones. For sync. */
    public suspend fun allForBook(bookId: String): List<Bookmark> =
        withContext(io) {
            db.bookmarkQueries
                .selectAllForBook(bookId)
                .executeAsList()
                .map { it.toModel() }
        }

    public suspend fun get(id: String): Bookmark? =
        withContext(io) {
            db.bookmarkQueries
                .selectById(id)
                .executeAsOneOrNull()
                ?.toModel()
        }

    /** Creates or edits a bookmark and marks it live. The book must already exist. */
    public suspend fun save(bookmark: Bookmark): Unit =
        withContext(io) {
            db.bookmarkQueries.upsert(
                id = bookmark.id,
                bookId = bookmark.bookId,
                positionMs = bookmark.positionMs,
                label = bookmark.label,
                createdAt = bookmark.createdAt,
                now = clock.nowMs(),
            )
        }

    public suspend fun softDelete(id: String): Unit =
        withContext(io) {
            db.bookmarkQueries.softDelete(clock.nowMs(), id)
        }

    public suspend fun changedSince(since: Long): List<Bookmark> =
        withContext(io) {
            db.bookmarkQueries
                .selectChangedSince(since)
                .executeAsList()
                .map { it.toModel() }
        }

    /** Sync-only: writes [bookmark] exactly as given. The book must be merged first. */
    public suspend fun merge(bookmark: Bookmark): Unit =
        withContext(io) {
            db.bookmarkQueries.merge(
                id = bookmark.id,
                bookId = bookmark.bookId,
                positionMs = bookmark.positionMs,
                label = bookmark.label,
                createdAt = bookmark.createdAt,
                updatedAt = bookmark.updatedAt,
                deleted = bookmark.deleted.toDb(),
            )
        }
}
