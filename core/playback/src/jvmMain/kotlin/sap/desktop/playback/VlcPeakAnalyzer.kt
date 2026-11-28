package sap.desktop.playback

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path

/**
 * Measures a book's loudness by having LibVLC decode each file to quiet, low-rate mono PCM in a
 * temporary file (far faster than playing it: an hour takes about half a second), then reading
 * one loudness level per second from that. [LibVlc.isAvailable] must be true first.
 */
public class VlcPeakAnalyzer(
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : PeakAnalyzer,
    AutoCloseable {
    private val factory: MediaPlayerFactory by lazy {
        MediaPlayerFactory("--no-video", "--aout=dummy", "--quiet")
    }

    override suspend fun analyze(files: List<AudioFile>): Waveform? =
        withContext(io) {
            val all = ByteArrayOutputStream()
            for (file in files) {
                val levels = levelsOf(file) ?: return@withContext null
                all.write(PcmLevels.fit(levels, secondsOf(file)))
            }
            Waveform(all.toByteArray())
        }

    private suspend fun levelsOf(file: AudioFile): ByteArray? {
        val raw = Files.createTempFile("sap-wave-", ".raw")
        try {
            if (!decode(file, raw)) return null
            val levels =
                Files
                    .newInputStream(
                        raw,
                    ).use { PcmLevels.fromStream(it, SAMPLES_PER_SECOND) }
            if (levels.isEmpty()) Napier.w("VLC decoded no audio from ${file.path}")
            return levels.takeIf { it.isNotEmpty() }
        } finally {
            Files.deleteIfExists(raw)
        }
    }

    private suspend fun decode(
        file: AudioFile,
        raw: Path,
    ): Boolean {
        val finished = CompletableDeferred<Boolean>()
        val player = factory.mediaPlayers().newMediaPlayer()
        val listener =
            object : MediaPlayerEventAdapter() {
                override fun finished(mediaPlayer: uk.co.caprica.vlcj.player.base.MediaPlayer) {
                    finished.complete(true)
                }

                override fun error(mediaPlayer: uk.co.caprica.vlcj.player.base.MediaPlayer) {
                    finished.complete(false)
                }
            }
        player.events().addMediaPlayerEventListener(listener)
        try {
            val sout =
                ":sout=#transcode{acodec=s16l,channels=1,samplerate=$SAMPLES_PER_SECOND}" +
                    ":std{access=file,mux=raw,dst=$raw}"
            if (!player.media().play(file.path, sout)) {
                Napier.w("VLC could not open ${file.path} to measure its loudness")
                return false
            }
            val done = withTimeoutOrNull(timeoutMs(file)) { finished.await() }
            if (done == null) Napier.w("Measuring the loudness of ${file.path} timed out")
            return done == true
        } finally {
            player.events().removeMediaPlayerEventListener(listener)
            player.controls().stop()
            // Releasing waits for the output file to be closed, so it is complete when read.
            player.release()
        }
    }

    override fun close() {
        factory.release()
    }

    private fun secondsOf(file: AudioFile): Int =
        (
            (file.durationMs + MS_PER_SECOND - 1) /
                MS_PER_SECOND
        ).toInt()

    private fun timeoutMs(file: AudioFile): Long =
        BASE_TIMEOUT_MS + file.durationMs / SLOWEST_SPEEDUP

    private companion object {
        /** One sample per millisecond keeps the temporary file small (about 7 MB per hour). */
        const val SAMPLES_PER_SECOND = 1_000
        const val MS_PER_SECOND = 1_000L
        const val BASE_TIMEOUT_MS = 60_000L

        /** Decoding is thousands of times faster than playing; allow it to be only 50 times. */
        const val SLOWEST_SPEEDUP = 50L
    }
}
