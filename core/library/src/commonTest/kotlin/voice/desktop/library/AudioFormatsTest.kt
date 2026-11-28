package voice.desktop.library

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioFormatsTest {
    @Test
    fun acceptsM4bCaseInsensitively() {
        assertTrue(AudioFormats.isAudio("Book.M4B"))
    }

    @Test
    fun rejectsDrmAndNonAudio() {
        assertFalse(AudioFormats.isAudio("book.aax"))
        assertFalse(AudioFormats.isAudio("book.aa"))
        assertFalse(AudioFormats.isAudio("cover.jpg"))
        assertFalse(AudioFormats.isAudio("noextension"))
    }
}
