package sap.desktop.playback

import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VlcChapterProbeTest {
    private val dir: Path = Files.createTempDirectory("chapter-probe")
    private var probe: VlcChapterProbe? = null

    @AfterTest
    fun cleanUp() {
        probe?.close()
        dir.toFile().deleteRecursively()
    }

    private fun probe(): VlcChapterProbe {
        assumeTrue("LibVLC is not installed", LibVlc.isAvailable())
        return VlcChapterProbe().also { probe = it }
    }

    @Test
    fun readsTheChaptersOfAnM4b() =
        runBlocking {
            val file =
                M4bFixture.write(
                    dir.resolve("book.m4b"),
                    9,
                    listOf(
                        "One" to 0L,
                        "Two" to 3_000L,
                        "Three" to 6_000L,
                    ),
                )
            val chapters = probe().probe(file.toString())
            assertEquals(listOf("One", "Two", "Three"), chapters.map { it.title })
            assertEquals(listOf(0L, 3_000L, 6_000L), chapters.map { it.offsetMs })
        }

    @Test
    fun aFileWithoutChaptersGivesAtMostOne() =
        runBlocking {
            val file = M4bFixture.write(dir.resolve("plain.m4b"), 3, emptyList())
            assertTrue(probe().probe(file.toString()).size <= 1)
        }

    @Test
    fun aMissingFileGivesNothing() =
        runBlocking {
            assertEquals(emptyList(), probe().probe(dir.resolve("gone.m4b").toString()))
        }
}
