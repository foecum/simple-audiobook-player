package sap.desktop.playback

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
    }

    @Test
    fun aFadeCanBeCancelledOrCutShortByTheEndOfTheBook() {
        assertTrue(PlaybackState.FADING.canTransitionTo(PlaybackState.PLAYING))
        assertTrue(PlaybackState.FADING.canTransitionTo(PlaybackState.COMPLETED))
        assertFalse(PlaybackState.FADING.canTransitionTo(PlaybackState.IDLE))
    }

    @Test
    fun cannotPauseFromIdle() {
        assertFalse(PlaybackState.IDLE.canTransitionTo(PlaybackState.PAUSED))
    }
}
