package sap.desktop.playback

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import sap.desktop.model.Book

/** Works out how loud each second of a book's files is. */
public fun interface PeakAnalyzer {
    /** The waveform of [files] laid end to end, or null if they could not be analysed. */
    public suspend fun analyze(files: List<AudioFile>): Waveform?
}

/** Keeps finished waveforms so a book is analysed once. */
public interface WaveformCache {
    /** The saved waveform, or null if none is saved or [files] have changed since. */
    public suspend fun load(
        bookId: String,
        files: List<AudioFile>,
    ): Waveform?

    public suspend fun save(
        bookId: String,
        files: List<AudioFile>,
        waveform: Waveform,
    )
}

/**
 * Hands out waveforms: from the cache if it has one, otherwise by analysing the book in the
 * background, one book at a time. Asking for a book that is already being analysed joins that
 * work. The work belongs to [scope], so a caller that stops waiting (the user opened another
 * book) does not cancel it: the result is still cached for next time.
 */
public class WaveformService(
    private val source: BookSource,
    private val analyzer: PeakAnalyzer,
    private val cache: WaveformCache,
    private val scope: CoroutineScope,
) {
    private val registry = Mutex()
    private val jobs = mutableMapOf<String, Deferred<Waveform?>>()
    private val oneAtATime = Mutex()

    /** The book's waveform, waiting for the analysis if it has to; null if it cannot be made. */
    public suspend fun waveformFor(book: Book): Waveform? {
        val job = registry.withLock { jobs.getOrPut(book.id) { scope.async { produce(book) } } }
        val result = job.await()
        // A failure is forgotten, so the book is tried again next time it is opened.
        if (result == null) registry.withLock { if (jobs[book.id] === job) jobs.remove(book.id) }
        return result
    }

    private suspend fun produce(book: Book): Waveform? {
        val files = filesOf(book) ?: return null
        val saved = cache.load(book.id, files)
        if (saved != null) return saved
        val made = oneAtATime.withLock { analyzer.analyze(files) }
        if (made != null) cache.save(book.id, files, made)
        return made
    }

    private suspend fun filesOf(book: Book): List<AudioFile>? =
        try {
            source.files(book)
        } catch (e: BookUnavailableException) {
            Napier.w("No waveform for '${book.title}': ${e.message}")
            null
        }
}
