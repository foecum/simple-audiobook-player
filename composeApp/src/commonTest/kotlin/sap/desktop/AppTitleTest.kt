package sap.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class AppTitleTest {
    @Test
    fun titleIsProductName() {
        assertEquals("Simple Audiobook Player", APP_TITLE)
    }
}
