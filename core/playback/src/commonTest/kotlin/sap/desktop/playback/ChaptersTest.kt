package sap.desktop.playback

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import sap.desktop.model.Chapter
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ChaptersTest {
    private val engine = FakeEngine()
    private var files = listOf<AudioFile>()
    private var embedded = mapOf<String, List<EmbeddedChapter>>()
    private val probed = mutableListOf<String>()

    private fun book(id: String = "b1") = Book(id, id, "Book", null, null, 100_000, 0, false, 0)

    private fun run(block: suspend TestScope.(TimelinePlayer) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val probe =
                ChapterProbe { path ->
                    probed += path
                    embedded[path].orEmpty()
                }
            block(TimelinePlayer(engine, { files }, backgroundScope, chapterProbe = probe))
        }

    private fun titles(player: TimelinePlayer) =
        player.chapters.value.map { it.title to it.startMs }

    @Test
    fun eachFileIsAChapterWithItsTitleTag() =
        run { player ->
            files =
                listOf(AudioFile("/b/1.mp3", 10_000, "Intro"), AudioFile("/b/2.mp3", 20_000, null))
            player.load(book())
            assertEquals(listOf<Pair<String?, Long>>("Intro" to 0, null to 10_000), titles(player))
            assertEquals(
                "b1",
                player.chapters.value
                    .first()
                    .bookId,
            )
            assertEquals(emptyList(), probed)
        }

    @Test
    fun chaptersAreEmptyBeforeLoadAndClearedWhenAnotherBookLoads() =
        run { player ->
            assertEquals(emptyList(), player.chapters.value)
            files = listOf(AudioFile("/b/1.mp3", 10_000, "A"))
            player.load(book())
            files = emptyList()
            player.load(book("b2"))
            assertEquals(emptyList(), player.chapters.value)
        }

    @Test
    fun embeddedChaptersReplaceTheFilesSingleEntry() =
        run { player ->
            files = listOf(AudioFile("/b/book.m4b", 60_000, "Book"))
            embedded =
                mapOf(
                    "/b/book.m4b" to
                        listOf(
                            EmbeddedChapter("One", 0),
                            EmbeddedChapter("Two", 20_000),
                            EmbeddedChapter("", 40_000),
                        ),
                )
            player.load(book())
            assertEquals(
                listOf<Pair<String?, Long>>("One" to 0, "Two" to 20_000, null to 40_000),
                titles(player),
            )
        }

    @Test
    fun aLateFirstEmbeddedChapterGetsALeadingEntry() =
        run { player ->
            files = listOf(AudioFile("/b/book.m4b", 60_000, "Book"))
            embedded =
                mapOf(
                    "/b/book.m4b" to
                        listOf(EmbeddedChapter("One", 5_000), EmbeddedChapter("Two", 30_000)),
                )
            player.load(book())
            assertEquals(
                listOf<Pair<String?, Long>>("Book" to 0, "One" to 5_000, "Two" to 30_000),
                titles(player),
            )
        }

    @Test
    fun embeddedChaptersAreOffsetByTheirFilesStartInAMultiFileBook() =
        run { player ->
            files =
                listOf(
                    AudioFile("/b/1.mp3", 10_000, "Intro"),
                    AudioFile("/b/2.m4a", 30_000, "Part"),
                    AudioFile("/b/3.mp3", 5_000, "Outro"),
                )
            embedded =
                mapOf("/b/2.m4a" to listOf(EmbeddedChapter("A", 0), EmbeddedChapter("B", 12_000)))
            player.load(book())
            assertEquals(
                listOf<Pair<String?, Long>>(
                    "Intro" to 0,
                    "A" to 10_000,
                    "B" to 22_000,
                    "Outro" to 40_000,
                ),
                titles(player),
            )
            assertEquals(listOf("/b/2.m4a"), probed)
        }

    @Test
    fun aSingleEmbeddedChapterKeepsTheFileEntry() =
        run { player ->
            files = listOf(AudioFile("/b/book.m4b", 60_000, "Book"))
            embedded = mapOf("/b/book.m4b" to listOf(EmbeddedChapter("Only", 0)))
            player.load(book())
            assertEquals(listOf<Pair<String?, Long>>("Book" to 0), titles(player))
        }

    @Test
    fun aProbeResultForAReplacedBookIsIgnored() =
        runTest(UnconfinedTestDispatcher()) {
            val gate = CompletableDeferred<Unit>()
            val probe =
                ChapterProbe {
                    gate.await()
                    listOf(EmbeddedChapter("Late", 0), EmbeddedChapter("Later", 1_000))
                }
            val player = TimelinePlayer(engine, { files }, backgroundScope, chapterProbe = probe)
            files = listOf(AudioFile("/b/book.m4b", 60_000, "Book"))
            player.load(book())
            files = listOf(AudioFile("/c/other.mp3", 10_000, "Other"))
            player.load(book("b2"))
            gate.complete(Unit)
            assertEquals(listOf<Pair<String?, Long>>("Other" to 0), titles(player))
        }

    @Test
    fun fakePlayerPublishesChaptersFromItsProvider() =
        runTest(UnconfinedTestDispatcher()) {
            val player =
                FakePlayer(backgroundScope, chaptersOf = { listOf(Chapter(it.id, "X", 0)) })
            player.load(book())
            assertEquals(listOf("X"), player.chapters.value.map { it.title })
        }
}
