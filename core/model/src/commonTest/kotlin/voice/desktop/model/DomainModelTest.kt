package voice.desktop.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DomainModelTest {
    @Test
    fun entitiesAreLiveByDefault() {
        val book = Book("id", "a/b", "T", null, null, null, 1, false, 1)
        val bookmark = Bookmark("id", "b", 0, null, 1, 1)
        assertFalse(book.deleted)
        assertFalse(bookmark.deleted)
    }

    @Test
    fun defaultSettingsUseDocumentedRewindDefaults() {
        val settings = Settings.default(deviceId = "dev", nowMs = 42)
        assertEquals(30_000, settings.autoRewindThresholdMs)
        assertEquals(15_000, settings.autoRewindMs)
        assertEquals(SyncBackendType.NONE, settings.syncBackend)
        assertEquals("dev", settings.deviceId)
    }
}
