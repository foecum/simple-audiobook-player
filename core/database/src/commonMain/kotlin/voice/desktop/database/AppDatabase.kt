package voice.desktop.database

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import voice.desktop.db.VoiceDatabase

/** The opened database and its repositories. Close it when the app quits. */
public class AppDatabase internal constructor(
    internal val driver: SqlDriver,
    clock: Clock,
    io: CoroutineDispatcher,
) : AutoCloseable {
    private val db = VoiceDatabase(driver)

    public val books: BookRepository = BookRepository(db, clock, io)
    public val progress: ProgressRepository = ProgressRepository(db, clock, io)
    public val bookmarks: BookmarkRepository = BookmarkRepository(db, clock, io)

    override fun close() {
        driver.close()
    }
}
