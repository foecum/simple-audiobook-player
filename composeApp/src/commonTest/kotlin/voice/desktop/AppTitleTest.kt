package voice.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class AppTitleTest {
    @Test
    fun titleIsProductName() {
        assertEquals("Voice Desktop", APP_TITLE)
    }
}
