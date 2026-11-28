package voice.desktop.database

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DatabaseFileTest {
    @Test
    fun usesWal() {
        assertEquals("WAL", DatabaseFile.JOURNAL_MODE)
    }

    @Test
    fun nameIsSqliteFile() {
        assertTrue(DatabaseFile.NAME.endsWith(".db"))
    }
}
