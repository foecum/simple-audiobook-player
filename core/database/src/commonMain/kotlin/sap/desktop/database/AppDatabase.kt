package sap.desktop.database

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import sap.desktop.db.SapDatabase

/** The opened database and its repositories. Close it when the app quits. */
public class AppDatabase internal constructor(
    internal val driver: SqlDriver,
    clock: Clock,
    io: CoroutineDispatcher,
) : AutoCloseable {
    private val db = SapDatabase(driver)

    public val books: BookRepository = BookRepository(db, clock, io)
    public val chapters: ChapterRepository = ChapterRepository(db, io)
    public val progress: ProgressRepository = ProgressRepository(db, clock, io)
    public val bookmarks: BookmarkRepository = BookmarkRepository(db, clock, io)

    override fun close() {
        driver.close()
    }
}
