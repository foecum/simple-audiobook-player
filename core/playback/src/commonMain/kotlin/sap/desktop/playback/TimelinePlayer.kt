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
import sap.desktop.model.Chapter
import kotlin.time.TimeSource

/**
 * A [Player] that plays a book as one timeline over an [AudioEngine], which plays a single file
 * at a time. Positions are book-wide: a book of three files is one long position range, and
 * seeking maps into the right file. When a file ends the next one starts.
 *
 * Not thread-safe: call it, and collect [scope], on one thread (the UI thread).
 */
@Suppress("TooManyFunctions") // The one place that drives the engine; helpers are extracted.
public class TimelinePlayer(
    private val engine: AudioEngine,
    private val source: BookSource,
    scope: CoroutineScope,
    private val settings: PlaybackSettings = PlaybackSettings(),
    timeSource: TimeSource = TimeSource.Monotonic,
    chapterProbe: ChapterProbe = ChapterProbe.None,
) : Player {
    private val mutableState = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = mutableState.asStateFlow()

    private var timeline = Timeline(emptyList())
    private var active: Active? = null
    private var loadCount = 0
    private var lastStop: Long? = null
    private val chapterLoader = ChapterLoader(scope, chapterProbe)
    override val chapters: StateFlow<List<Chapter>> = chapterLoader.chapters
    private val rewind = AutoRewindPolicy(timeSource, settings.autoRewind)
    private val fader = Fader(engine, scope, ::onFadeFinished)
    private val listener: Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) { engine.events.collect(::onEvent) }

    override suspend fun load(
        book: Book,
        startMs: Long,
    ) {
        val ticket = ++loadCount
        fader.cancel()
        rewind.disarm()
        engine.stop()
        active = null
        lastStop = null
        chapterLoader.clear()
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
        chapterLoader.load(book.id, timeline)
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
        if (current.state == PlaybackState.FADING) {
            fader.cancel()
            mutableState.update { it.copy(state = PlaybackState.PLAYING, error = null) }
            return
        }
        val completed = current.state == PlaybackState.COMPLETED
        val back = if (current.state == PlaybackState.PAUSED) rewind.takeRewindMs() else 0
        rewind.disarm()
        val from = if (completed) 0 else (current.positionMs - back).coerceAtLeast(0)
        val spot = timeline.locate(from)
        val running = active
        if (running != null && running.index == spot.index) {
            if (back > 0) engine.seekTo(spot.offsetMs)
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
        fader.cancel()
        engine.pause()
        rewind.onPaused()
        mutableState.update { it.copy(state = PlaybackState.PAUSED) }
    }

    override fun fadeOutAndPause(durationMs: Long) {
        if (mutableState.value.state != PlaybackState.PLAYING) return
        mutableState.update { it.copy(state = PlaybackState.FADING) }
        fader.start(durationMs)
    }

    private fun onFadeFinished() {
        if (mutableState.value.state != PlaybackState.FADING) return
        engine.pause()
        fader.cancel()
        rewind.onPaused()
        mutableState.update { it.copy(state = PlaybackState.PAUSED) }
    }

    override fun seekTo(positionMs: Long) {
        if (mutableState.value.bookId == null || timeline.isEmpty) return
        val target = positionMs.coerceIn(0, timeline.totalMs)
        rewind.disarm()
        lastStop = null
        val spot = timeline.locate(target)
        val running = active
        when {
            running != null && running.index == spot.index -> engine.seekTo(spot.offsetMs)
            isLive ->
                active =
                    Active(spot.index, engine.start(timeline.files[spot.index].path, spot.offsetMs))
            else -> {
                if (running != null) engine.stop()
                active = null
            }
        }
        mutableState.update { it.copy(positionMs = target) }
    }

    override fun close() {
        fader.cancel()
        listener.cancel()
        chapterLoader.clear()
        engine.close()
    }

    private fun onEvent(event: EngineEvent) {
        val running = active
        if (running == null || event.id != running.id) return
        when (event) {
            is EngineEvent.TimeChanged -> {
                if (!isLive) return
                val file = timeline.files[running.index]
                val position =
                    timeline.startOf(running.index) + event.timeMs.coerceIn(0, file.durationMs)
                val boundary = chapterEndPassed(position)
                if (boundary == null) {
                    mutableState.update { it.copy(positionMs = position) }
                } else {
                    stopAt(boundary, running)
                }
            }
            is EngineEvent.Ended -> onEnded(running)
            is EngineEvent.Failed -> {
                val name = timeline.files[running.index].path.substringAfterLast('/')
                Napier.w("Playback of $name failed: ${event.message}")
                fader.cancel()
                engine.stop()
                active = null
                mutableState.update {
                    val next = if (isLive) PlaybackState.PAUSED else it.state
                    it.copy(state = next, error = "Cannot play $name: ${event.message}")
                }
            }
        }
    }

    private fun onEnded(running: Active) {
        if (!isLive) return
        val next = running.index + 1
        if (next < timeline.files.size &&
            mutableState.value.state == PlaybackState.PLAYING &&
            settings.stopAtChapterEnd()
        ) {
            // A file always ends a chapter, so with "stop at chapter end" playback waits here.
            active = null
            lastStop = timeline.startOf(next)
            mutableState.update {
                it.copy(
                    state = PlaybackState.PAUSED,
                    positionMs = timeline.startOf(next),
                )
            }
        } else if (next < timeline.files.size) {
            active = Active(next, engine.start(timeline.files[next].path, 0))
            mutableState.update { it.copy(positionMs = timeline.startOf(next)) }
        } else {
            active = null
            fader.cancel()
            mutableState.update {
                it.copy(
                    state = PlaybackState.COMPLETED,
                    positionMs = timeline.totalMs,
                )
            }
        }
    }

    /** The chapter start that playing up to [position] passes, if "stop at chapter end" is on. */
    private fun chapterEndPassed(position: Long): Long? {
        if (mutableState.value.state != PlaybackState.PLAYING ||
            !settings.stopAtChapterEnd()
        ) {
            return null
        }
        val boundary =
            ChapterNavigation.boundaryBetween(
                chapters.value,
                mutableState.value.positionMs,
                position,
            )
        return boundary?.takeIf { it != lastStop }
    }

    /**
     * Pauses exactly at [boundary]; resuming starts the next chapter. No auto-rewind is armed:
     * it would replay the end of the previous chapter.
     */
    private fun stopAt(
        boundary: Long,
        running: Active,
    ) {
        lastStop = boundary
        val spot = timeline.locate(boundary)
        if (spot.index == running.index) engine.seekTo(spot.offsetMs)
        engine.pause()
        mutableState.update { it.copy(state = PlaybackState.PAUSED, positionMs = boundary) }
    }

    /** True while audio is (or is fading) playing. */
    private val isLive: Boolean
        get() =
            mutableState.value.state.let {
                it == PlaybackState.PLAYING ||
                    it == PlaybackState.FADING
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
