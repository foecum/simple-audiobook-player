package sap.desktop.playback

/** States of the playback state machine (AGENTS.md §7). */
public enum class PlaybackState {
    IDLE,
    PLAYING,
    PAUSED,
    FADING,
    COMPLETED,
    ;

    /** True when [next] is a legal transition from this state. */
    public fun canTransitionTo(next: PlaybackState): Boolean = next in allowedNext()

    private fun allowedNext(): Set<PlaybackState> =
        when (this) {
            IDLE -> setOf(PLAYING)
            PLAYING -> setOf(PAUSED, FADING, COMPLETED)
            PAUSED -> setOf(PLAYING)
            FADING -> setOf(PAUSED, PLAYING, COMPLETED)
            COMPLETED -> setOf(PLAYING, IDLE)
        }
}
