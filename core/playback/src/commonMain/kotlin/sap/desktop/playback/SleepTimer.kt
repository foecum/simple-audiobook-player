package sap.desktop.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the sleep timer is doing. */
public sealed interface SleepTimerState {
    public data object Off : SleepTimerState

    /** Counting down; time only passes while the book is playing. */
    public data class Running(
        val remainingMs: Long,
        /** True when the timer ends at the end of the current chapter, not after a set time. */
        val atChapterEnd: Boolean = false,
    ) : SleepTimerState

    /** The volume is fading out; playback pauses when it reaches silence. */
    public data object Fading : SleepTimerState
}

/**
 * Pauses playback after a set listening time. The countdown runs only while the [player] is
 * playing, in whole seconds. When [fadeMs] remain, the player fades out, so the sound is gone
 * exactly when the chosen time is up.
 */
public class SleepTimer(
    private val player: Player,
    private val scope: CoroutineScope,
    private val fadeMs: Long = DEFAULT_FADE_MS,
) {
    private val mutableState = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)
    public val state: StateFlow<SleepTimerState> = mutableState.asStateFlow()

    private var job: Job? = null

    /** Starts (or restarts) the timer for [durationMs] of listening. */
    public fun start(durationMs: Long) {
        begin(durationMs, atChapterEnd = false) { remaining, elapsed -> remaining - elapsed }
    }

    /**
     * Starts (or restarts) the timer so playback fades out to silence exactly at the end of the
     * chapter being played. Seeking elsewhere moves the end with you. The time is book time.
     */
    public fun startAtChapterEnd() {
        begin(untilChapterEnd(), atChapterEnd = true) { _, _ -> untilChapterEnd() }
    }

    private fun untilChapterEnd(): Long {
        val current = player.state.value
        val total = current.durationMs ?: current.positionMs
        val bookMs =
            ChapterNavigation.endOf(player.chapters.value, total, current.positionMs) -
                current.positionMs
        // Audio plays faster than the clock at speeds above 1, so the time left is shorter.
        return (bookMs / current.speed).toLong()
    }

    private fun begin(
        initialMs: Long,
        atChapterEnd: Boolean,
        advance: (remaining: Long, elapsed: Long) -> Long,
    ) {
        cancel()
        mutableState.value = SleepTimerState.Running(initialMs, atChapterEnd)
        job = scope.launch { run(initialMs, atChapterEnd, advance) }
    }

    /** Stops the timer. If the volume is already fading, playback carries on at full volume. */
    public fun cancel() {
        job?.cancel()
        job = null
        mutableState.value = SleepTimerState.Off
        if (player.state.value.state == PlaybackState.FADING) player.play()
    }

    private suspend fun run(
        initialMs: Long,
        atChapterEnd: Boolean,
        advance: (remaining: Long, elapsed: Long) -> Long,
    ) {
        var remaining = initialMs
        while (remaining > fadeMs) {
            awaitPlaying()
            // Whole seconds, except the last step, which lands exactly where the fade begins.
            val step = minOf(TICK_MS, remaining - fadeMs)
            delay(step)
            if (player.state.value.state == PlaybackState.PLAYING) {
                remaining = advance(remaining, step)
                mutableState.value =
                    SleepTimerState.Running(remaining.coerceAtLeast(0), atChapterEnd)
            }
        }
        awaitPlaying()
        fadeOut()
    }

    private suspend fun awaitPlaying() {
        player.state.first { it.state == PlaybackState.PLAYING }
    }

    private suspend fun fadeOut() {
        mutableState.value = SleepTimerState.Fading
        player.fadeOutAndPause(fadeMs)
        player.state.first { it.state != PlaybackState.FADING }
        job = null
        mutableState.value = SleepTimerState.Off
    }

    private companion object {
        const val TICK_MS = 1_000L
    }
}
