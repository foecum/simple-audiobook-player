package voice.desktop.database

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import voice.desktop.db.VoiceDatabase
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

public object DatabaseFactory {
    /**
     * Opens (creating or migrating as needed) the database file at [path] in WAL mode with
     * foreign keys enforced. Parent directories are created.
     */
    public fun open(
        path: Path,
        clock: Clock = Clock.System,
        io: CoroutineDispatcher = Dispatchers.IO,
    ): AppDatabase {
        path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        return AppDatabase(createDriver("jdbc:sqlite:${path.toAbsolutePath()}"), clock, io)
    }

    /** A throwaway in-memory database, for tests. */
    public fun inMemory(
        clock: Clock = Clock.System,
        io: CoroutineDispatcher = Dispatchers.IO,
    ): AppDatabase = AppDatabase(createDriver(JdbcSqliteDriver.IN_MEMORY), clock, io)

    internal fun createDriver(url: String): SqlDriver {
        val properties =
            Properties().apply {
                setProperty("foreign_keys", "true")
                setProperty("journal_mode", DatabaseFile.JOURNAL_MODE)
            }
        return JdbcSqliteDriver(url, properties, VoiceDatabase.Schema)
    }
}
