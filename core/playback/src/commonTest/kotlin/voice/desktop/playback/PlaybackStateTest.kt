package voice.desktop.playback

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackStateTest {
    @Test
    fun playPausePlayIsLegal() {
        assertTrue(PlaybackState.IDLE.canTransitionTo(PlaybackState.PLAYING))
        assertTrue(PlaybackState.PLAYING.canTransitionTo(PlaybackState.PAUSED))
        assertTrue(PlaybackState.PAUSED.canTransitionTo(PlaybackState.PLAYING))
    }

    @Test
    fun sleepTimerFadesThenPauses() {
        assertTrue(PlaybackState.PLAYING.canTransitionTo(PlaybackState.FADING))
        assertTrue(PlaybackState.FADING.canTransitionTo(PlaybackState.PAUSED))
        assertFalse(PlaybackState.FADING.canTransitionTo(PlaybackState.PLAYING))
    }

    @Test
    fun cannotPauseFromIdle() {
        assertFalse(PlaybackState.IDLE.canTransitionTo(PlaybackState.PAUSED))
    }
}
