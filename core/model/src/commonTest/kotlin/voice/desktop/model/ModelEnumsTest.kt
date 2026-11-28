package voice.desktop.model

import kotlin.test.Test
import kotlin.test.assertEquals

class ModelEnumsTest {
    @Test
    fun syncIsDisabledByDefaultChoice() {
        assertEquals(SyncBackendType.NONE, SyncBackendType.entries.first())
    }

    @Test
    fun themeHasSystemFirst() {
        assertEquals(Theme.SYSTEM, Theme.entries.first())
    }
}
