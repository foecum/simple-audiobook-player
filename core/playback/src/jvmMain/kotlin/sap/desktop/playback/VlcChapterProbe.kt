package sap.desktop.playback

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Reads embedded chapters with LibVLC. LibVLC 3 only lists chapters once a player has opened
 * the file, so each probe plays it on a private player whose audio goes to the "dummy" output
 * (silent, no device) just long enough to read the list. [LibVlc.isAvailable] must be true first.
 */
public class VlcChapterProbe(
    private val timeout: Duration = DEFAULT_TIMEOUT,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ChapterProbe,
    AutoCloseable {
    private val factory: MediaPlayerFactory by lazy {
        MediaPlayerFactory("--no-video", "--aout=dummy", "--quiet")
    }
    private val one = Mutex()

    override suspend fun probe(path: String): List<EmbeddedChapter> =
        one.withLock {
            withContext(io) {
                val player = factory.mediaPlayers().newMediaPlayer()
                try {
                    read(player, path)
                } finally {
                    player.controls().stop()
                    player.release()
                }
            }
        }

    private suspend fun read(
        player: MediaPlayer,
        path: String,
    ): List<EmbeddedChapter> {
        if (!player.media().play(path)) {
            Napier.w("VLC could not open $path to look for chapters")
            return emptyList()
        }
        var waited = Duration.ZERO
        while (waited < timeout) {
            if (player.chapters().count() > 0) {
                val found = player.chapters().descriptions()
                if (found.isNotEmpty()) return found.map { EmbeddedChapter(it.name(), it.offset()) }
            }
            delay(POLL)
            waited += POLL
        }
        return emptyList()
    }

    override fun close() {
        factory.release()
    }

    private companion object {
        val DEFAULT_TIMEOUT: Duration = 4.seconds
        val POLL: Duration = Duration.parse("50ms")
    }
}
