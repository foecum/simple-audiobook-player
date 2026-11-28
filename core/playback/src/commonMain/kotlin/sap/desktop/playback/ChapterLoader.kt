package sap.desktop.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import sap.desktop.model.Chapter

/** Chapters embedded in one file: a title and where each starts inside that file. */
public data class EmbeddedChapter(
    val title: String?,
    val offsetMs: Long,
)

/** Reads the chapters a file carries inside itself. */
public fun interface ChapterProbe {
    /**
     * The chapters embedded in the file at [path], or an empty list if there are none or they
     * cannot be read. Implementations report their own problems and do not throw.
     */
    public suspend fun probe(path: String): List<EmbeddedChapter>

    public companion object {
        /** A probe that finds nothing, for players whose files never carry chapters. */
        public val None: ChapterProbe = ChapterProbe { emptyList() }
    }
}

/**
 * Builds the chapter list of a loaded book. Every file is a chapter at once; files in container
 * formats that can carry chapters are then probed, and their own chapters replace the file's
 * single entry when they have two or more.
 */
internal class ChapterLoader(
    private val scope: CoroutineScope,
    private val probe: ChapterProbe,
) {
    private val mutable = MutableStateFlow<List<Chapter>>(emptyList())
    val chapters: StateFlow<List<Chapter>> = mutable.asStateFlow()

    private var job: Job? = null

    fun clear() {
        job?.cancel()
        job = null
        mutable.value = emptyList()
    }

    fun load(
        bookId: String,
        timeline: Timeline,
    ) {
        clear()
        mutable.value =
            timeline.files.mapIndexed {
                i,
                file,
                ->
                Chapter(bookId, file.title, timeline.startOf(i))
            }
        val probeable = timeline.files.indices.filter { canHoldChapters(timeline.files[it].path) }
        if (probeable.isEmpty()) return
        job =
            scope.launch {
                val embedded = probeable.associateWith { probe.probe(timeline.files[it].path) }
                if (embedded.values.any { it.size > 1 }) {
                    mutable.value =
                        merge(bookId, timeline, embedded)
                }
            }
    }

    private fun merge(
        bookId: String,
        timeline: Timeline,
        embedded: Map<Int, List<EmbeddedChapter>>,
    ): List<Chapter> =
        timeline.files.flatMapIndexed { index, file ->
            val start = timeline.startOf(index)
            val inside = embedded[index].orEmpty().sortedBy { it.offsetMs }
            if (inside.size < 2) {
                listOf(Chapter(bookId, file.title, start))
            } else {
                val own =
                    inside.map {
                        Chapter(
                            bookId,
                            it.title?.ifBlank { null },
                            start + it.offsetMs.coerceIn(0, file.durationMs),
                        )
                    }
                // Cover the whole file even if its first marker is late.
                if (own.first().startMs >
                    start
                ) {
                    listOf(Chapter(bookId, file.title, start)) + own
                } else {
                    own
                }
            }
        }

    private fun canHoldChapters(path: String): Boolean =
        path.substringAfterLast('.').lowercase() in CHAPTER_FORMATS

    private companion object {
        val CHAPTER_FORMATS = setOf("m4b", "m4a", "mp4", "mka")
    }
}
