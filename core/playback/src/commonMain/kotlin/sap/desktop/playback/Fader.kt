package sap.desktop.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ramps an [AudioEngine]'s volume linearly from [fullVolume] (normal, or boosted) to silence,
 * then calls [onSilent]. The caller pauses there. Cancelling (also needed after [onSilent]) puts
 * the volume back to [fullVolume] at once.
 */
internal class Fader(
    private val engine: AudioEngine,
    private val scope: CoroutineScope,
    private val fullVolume: () -> Int,
    private val onSilent: () -> Unit,
) {
    private var job: Job? = null
    private var altered = false

    fun start(durationMs: Long) {
        cancel()
        altered = true
        val steps = (durationMs / STEP_MS).toInt().coerceAtLeast(1)
        job =
            scope.launch {
                val full = fullVolume()
                for (step in 1..steps) {
                    delay(durationMs / steps)
                    engine.setVolume(full - full * step / steps)
                }
                job = null
                onSilent()
            }
    }

    /** Stops a fade in progress and restores full volume. Does nothing if volume is untouched. */
    fun cancel() {
        job?.cancel()
        job = null
        if (altered) engine.setVolume(fullVolume())
        altered = false
    }

    private companion object {
        const val STEP_MS = 100L
    }
}
