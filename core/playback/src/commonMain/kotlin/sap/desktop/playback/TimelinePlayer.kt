package sap.desktop.playback

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import sap.desktop.model.Book

/**
 * A [Player] that plays a book as one timeline over an [AudioEngine], which plays a single file
 * at a time. Positions are book-wide: a book of three files is one long position range, and
 * seeking maps into the right file. When a file ends the next one starts.
 *
 * Not thread-safe: call it, and collect [scope], on one thread (the UI thread).
 */
public class TimelinePlayer(
    private val engine: AudioEngine,
    private val source: BookSource,
    scope: CoroutineScope,
) : Player {
    private val mutableState = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = mutableState.asStateFlow()

    private var timeline = Timeline(emptyList())
    private var active: Active? = null
    private var loadCount = 0
    private val listener: Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) { engine.events.collect(::onEvent) }

    override suspend fun load(
        book: Book,
        startMs: Long,
    ) {
        val ticket = ++loadCount
        engine.stop()
        active = null
        timeline = Timeline(emptyList())
        mutableState.value =
            PlayerState(
                bookId = book.id,
                positionMs = startMs.coerceAtLeast(0),
                durationMs = book.durationMs,
            )
        val files =
            try {
                source.files(book)
            } catch (e: BookUnavailableException) {
                Napier.w("Cannot play '${book.title}': ${e.message}", e)
                if (ticket == loadCount) mutableState.update { it.copy(error = e.message) }
                return
            }
        if (ticket != loadCount) return
        timeline = Timeline(files)
        mutableState.update {
            it.copy(
                positionMs = it.positionMs.coerceIn(0, timeline.totalMs),
                durationMs = timeline.totalMs,
                error = if (files.isEmpty()) "This book has no playable audio files." else null,
            )
        }
    }

    override fun play() {
        val current = mutableState.value
        val ready = current.bookId != null && !timeline.isEmpty
        if (!ready || !current.state.canTransitionTo(PlaybackState.PLAYING)) return
        val from = if (current.state == PlaybackState.COMPLETED) 0 else current.positionMs
        val spot = timeline.locate(from)
        val running = active
        if (running != null && running.index == spot.index) {
            engine.resume()
        } else {
            active =
                Active(spot.index, engine.start(timeline.files[spot.index].path, spot.offsetMs))
        }
        mutableState.update {
            it.copy(
                state = PlaybackState.PLAYING,
                positionMs = from,
                error = null,
            )
        }
    }

    override fun pause() {
        if (!mutableState.value.state.canTransitionTo(PlaybackState.PAUSED)) return
        engine.pause()
        mutableState.update { it.copy(state = PlaybackState.PAUSED) }
    }

    override fun seekTo(positionMs: Long) {
        if (mutableState.value.bookId == null || timeline.isEmpty) return
        val target = positionMs.coerceIn(0, timeline.totalMs)
        val spot = timeline.locate(target)
        val running = active
        when {
            running != null && running.index == spot.index -> engine.seekTo(spot.offsetMs)
            mutableState.value.state == PlaybackState.PLAYING ->
                active =
                    Active(spot.index, engine.start(timeline.files[spot.index].path, spot.offsetMs))
            else -> dropEngineFile()
        }
        mutableState.update { it.copy(positionMs = target) }
    }

    override fun close() {
        listener.cancel()
        engine.close()
    }

    private fun onEvent(event: EngineEvent) {
        val running = active
        if (running == null || event.id != running.id) return
        when (event) {
            is EngineEvent.TimeChanged -> onTime(running, event.timeMs)
            is EngineEvent.Ended -> onEnded(running)
            is EngineEvent.Failed -> onFailed(running, event.message)
        }
    }

    private fun onTime(
        running: Active,
        timeMs: Long,
    ) {
        if (mutableState.value.state != PlaybackState.PLAYING) return
        val file = timeline.files[running.index]
        val position = timeline.startOf(running.index) + timeMs.coerceIn(0, file.durationMs)
        mutableState.update { it.copy(positionMs = position) }
    }

    private fun onEnded(running: Active) {
        if (mutableState.value.state != PlaybackState.PLAYING) return
        val next = running.index + 1
        if (next < timeline.files.size) {
            active = Active(next, engine.start(timeline.files[next].path, 0))
            mutableState.update { it.copy(positionMs = timeline.startOf(next)) }
        } else {
            active = null
            mutableState.update {
                it.copy(
                    state = PlaybackState.COMPLETED,
                    positionMs = timeline.totalMs,
                )
            }
        }
    }

    private fun onFailed(
        running: Active,
        message: String,
    ) {
        val name = timeline.files[running.index].path.substringAfterLast('/')
        Napier.w("Playback of $name failed: $message")
        dropEngineFile()
        mutableState.update {
            val next = if (it.state == PlaybackState.PLAYING) PlaybackState.PAUSED else it.state
            it.copy(state = next, error = "Cannot play $name: $message")
        }
    }

    private fun dropEngineFile() {
        if (active != null) engine.stop()
        active = null
    }

    /** The file loaded in the engine and the id its events carry. */
    private class Active(
        val index: Int,
        val id: Long,
    )
}

/** Where a book-wide position falls: file [index] and the time inside it. */
internal data class Spot(
    val index: Int,
    val offsetMs: Long,
)

/** The files of a book laid end to end. */
internal class Timeline(
    val files: List<AudioFile>,
) {
    private val starts: List<Long> =
        files.runningFold(0L) { sum, file -> sum + file.durationMs }.dropLast(1)

    val totalMs: Long = files.sumOf { it.durationMs }
    val isEmpty: Boolean get() = files.isEmpty()

    fun startOf(index: Int): Long = starts[index]

    /** The file holding [positionMs]; the very end maps to the end of the last file. */
    fun locate(positionMs: Long): Spot {
        val index = starts.indexOfLast { it <= positionMs }.coerceAtLeast(0)
        return Spot(index, (positionMs - starts[index]).coerceAtMost(files[index].durationMs))
    }
}
