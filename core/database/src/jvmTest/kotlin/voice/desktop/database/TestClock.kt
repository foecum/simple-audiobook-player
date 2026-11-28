package voice.desktop.database

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.Dispatchers
import voice.desktop.model.Book

class TestClock(
    var now: Long = 1_000,
) : Clock {
    override fun nowMs(): Long = now
}

fun testDb(clock: Clock): AppDatabase = DatabaseFactory.inMemory(clock, Dispatchers.Unconfined)

fun book(
    id: String = "b1",
    title: String = "Title",
) = Book(id, "folder/$id", title, "Author", "cover.jpg", 10_000, 1, false, 0)

fun SqlDriver.strings(sql: String): List<String> =
    executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            val rows = mutableListOf<String>()
            while (cursor.next().value) rows += cursor.getString(0)!!
            QueryResult.Value(rows)
        },
        parameters = 0,
    ).value
