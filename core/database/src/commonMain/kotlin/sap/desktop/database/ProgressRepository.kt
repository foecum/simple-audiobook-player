package sap.desktop.database

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import sap.desktop.db.SapDatabase
import sap.desktop.model.Progress

/**
 * Per-book listening position. Debouncing (at most one write per 5 s during playback) is the
 * caller's job; this class only guarantees `updated_at` is stamped on every write.
 */
public class ProgressRepository internal constructor(
    private val db: SapDatabase,
    private val clock: Clock,
    private val io: CoroutineDispatcher,
) {
    /** The progress of every book that has any, re-emitted whenever one changes. */
    public fun observeAll(): Flow<List<Progress>> =
        db.progressQueries
            .selectAll()
            .asFlow()
            .mapToList(io)
            .map { rows -> rows.map { it.toModel() } }

    public suspend fun get(bookId: String): Progress? =
        withContext(io) {
            db.progressQueries
                .selectByBookId(bookId)
                .executeAsOneOrNull()
                ?.toModel()
        }

    /** The book must already exist (foreign key). */
    public suspend fun save(
        bookId: String,
        positionMs: Long,
        speed: Float,
    ): Unit =
        withContext(io) {
            db.progressQueries.upsert(bookId, positionMs, speed.toDouble(), clock.nowMs())
        }

    public suspend fun changedSince(since: Long): List<Progress> =
        withContext(io) {
            db.progressQueries
                .selectChangedSince(since)
                .executeAsList()
                .map { it.toModel() }
        }

    /** Sync-only: writes [progress] as given. The book must be merged first. */
    public suspend fun merge(progress: Progress): Unit =
        withContext(io) {
            db.progressQueries.merge(
                progress.bookId,
                progress.positionMs,
                progress.speed.toDouble(),
                progress.updatedAt,
            )
        }
}
