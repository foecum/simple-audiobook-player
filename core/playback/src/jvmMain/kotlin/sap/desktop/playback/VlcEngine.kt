package sap.desktop.playback

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.merge
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.util.concurrent.atomic.AtomicLong

/**
 * An [AudioEngine] on LibVLC through vlcj. [LibVlc.isAvailable] must be true first.
 *
 * VLC reports from its own threads, so [events] are plain flow emissions the collector moves
 * to its own thread; this class never calls VLC from inside one of those callbacks.
 *
 * The spread operator copies vlcj's varargs once per file or at startup, never in a hot path.
 */
@Suppress("SpreadOperator", "TooManyFunctions") // Implements the whole AudioEngine interface.
public class VlcEngine(
    vararg libVlcArgs: String = arrayOf("--no-video"),
) : AudioEngine {
    private val factory = MediaPlayerFactory(*libVlcArgs)
    private val player: MediaPlayer = factory.mediaPlayers().newMediaPlayer()
    private val currentId = AtomicLong()

    // VLC raises no event when it refuses to open a file at all, so that case is reported here.
    private val refused = MutableSharedFlow<EngineEvent>(extraBufferCapacity = REFUSED_BUFFER)

    override val events: Flow<EngineEvent> =
        merge(vlcEvents(), refused)

    private fun vlcEvents(): Flow<EngineEvent> =
        callbackFlow {
            val listener =
                object : MediaPlayerEventAdapter() {
                    override fun timeChanged(
                        mediaPlayer: MediaPlayer,
                        newTime: Long,
                    ) {
                        trySend(EngineEvent.TimeChanged(currentId.get(), newTime))
                    }

                    override fun finished(mediaPlayer: MediaPlayer) {
                        trySend(EngineEvent.Ended(currentId.get()))
                    }

                    override fun error(mediaPlayer: MediaPlayer) {
                        trySend(EngineEvent.Failed(currentId.get(), "VLC could not play the file"))
                    }
                }
            player.events().addMediaPlayerEventListener(listener)
            awaitClose { player.events().removeMediaPlayerEventListener(listener) }
        }

    override fun start(
        path: String,
        startMs: Long,
    ): Long {
        val id = currentId.incrementAndGet()
        val options =
            if (startMs >
                0
            ) {
                arrayOf(":start-time=${startMs / MS_PER_SECOND}")
            } else {
                emptyArray()
            }
        if (!player.media().play(path, *options)) {
            refused.tryEmit(EngineEvent.Failed(id, "VLC could not open the file"))
        }
        return id
    }

    override fun resume() {
        player.controls().setPause(false)
    }

    override fun pause() {
        player.controls().setPause(true)
    }

    override fun seekTo(timeMs: Long) {
        player.controls().setTime(timeMs)
    }

    override fun setRate(rate: Float) {
        player.controls().setRate(rate)
    }

    /** The rate LibVLC reports (for tests). */
    internal fun rate(): Float = player.status().rate()

    override fun setVolume(percent: Int) {
        player.audio().setVolume(percent)
    }

    override fun stop() {
        player.controls().stop()
    }

    override fun close() {
        player.release()
        factory.release()
    }

    private companion object {
        const val MS_PER_SECOND = 1000.0
        const val REFUSED_BUFFER = 8
    }
}
