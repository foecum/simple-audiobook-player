package voice.desktop.database

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SchemaTest {
    @Test
    fun freshDatabaseHasAllTablesAndIndexes() {
        testDb(TestClock()).use { db ->
            val names = db.driver.strings("SELECT name FROM sqlite_master").toSet()
            assertTrue(
                names.containsAll(
                    listOf(
                        "book",
                        "progress",
                        "bookmark",
                        "chapter",
                        "idx_book_updated_at",
                        "idx_bookmark_updated_at",
                    ),
                ),
                "found: $names",
            )
        }
    }

    @Test
    fun reopeningExistingFileKeepsDataAndSchema() =
        runTest {
            val file = Files.createTempDirectory("voice-db").resolve("sub/voice.db")
            val clock = TestClock()
            DatabaseFactory
                .open(
                    file,
                    clock,
                    Dispatchers.Unconfined,
                ).use { it.books.upsert(book()) }
            DatabaseFactory.open(file, clock, Dispatchers.Unconfined).use { db ->
                assertEquals("Title", db.books.get("b1")?.title)
                val tables = db.driver.strings("SELECT name FROM sqlite_master WHERE type='table'")
                assertEquals(1, tables.count { it == "book" })
            }
        }

    @Test
    fun fileDatabaseUsesWalAndEnforcesForeignKeys() {
        val file = Files.createTempDirectory("voice-db").resolve("voice.db")
        DatabaseFactory.open(file, TestClock(), Dispatchers.Unconfined).use { db ->
            assertEquals(listOf("wal"), db.driver.strings("PRAGMA journal_mode"))
            assertEquals(listOf("1"), db.driver.strings("PRAGMA foreign_keys"))
        }
    }
}
