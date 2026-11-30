package sap.desktop.database

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import sap.desktop.db.SapDatabase

/** The opened database and its repositories. Close it when the app quits. */
public class AppDatabase internal constructor(
    internal val driver: SqlDriver,
    clock: Clock,
    private val io: CoroutineDispatcher,
) : AutoCloseable {
    private val db = SapDatabase(driver)

    public val books: BookRepository = BookRepository(db, clock, io)
    public val chapters: ChapterRepository = ChapterRepository(db, io)
    public val progress: ProgressRepository = ProgressRepository(db, clock, io)
    public val bookmarks: BookmarkRepository = BookmarkRepository(db, clock, io)

    /** Sync only: the newest `updated_at` of any book, progress or bookmark row, or 0. */
    public suspend fun newestStamp(): Long =
        withContext(io) {
            db.bookQueries
                .newestUpdatedAt()
                .executeAsOne()
                .newest ?: 0L
        }

    override fun close() {
        driver.close()
    }
}
