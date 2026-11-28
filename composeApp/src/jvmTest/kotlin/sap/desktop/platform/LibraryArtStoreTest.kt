package sap.desktop.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.images.ArtworkFactory
import sap.desktop.FakeConfigStore
import sap.desktop.model.Book
import sap.desktop.ui.art.ArtException
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryArtStoreTest {
    private val root: Path = Files.createTempDirectory("art-root")
    private val covers: Path = Files.createTempDirectory("art-covers")

    @AfterTest
    fun cleanUp() {
        root.toFile().deleteRecursively()
        covers.toFile().deleteRecursively()
    }

    private fun book(folder: String = "Dune") =
        Book("id1", folder, "Dune", null, null, 1_000, 0, false, 0)

    private fun png(
        path: Path,
        width: Int = 40,
        height: Int = 40,
    ): Path {
        Files.createDirectories(path.parent)
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        ImageIO.write(image, "png", path.toFile())
        return path
    }

    private fun kotlinx.coroutines.test.TestScope.store(): LibraryArtStore {
        val holder = SettingsHolder(FakeConfigStore(root.toString()), backgroundScope)
        return LibraryArtStore(holder, covers, Dispatchers.Unconfined)
    }

    @Test
    fun aBookWithNoArtHasNone() =
        runTest(UnconfinedTestDispatcher()) {
            silentMp3(root.resolve("Dune/1.mp3"))
            assertNull(store().load(book(), 256))
        }

    @Test
    fun usesTheImageBesideTheBook() =
        runTest(UnconfinedTestDispatcher()) {
            silentMp3(root.resolve("Dune/1.mp3"))
            png(root.resolve("Dune/cover.png"), 40, 20)
            val art = assertNotNull(store().load(book(), 256))
            assertEquals(40, art.width)
            assertEquals(20, art.height)
        }

    @Test
    fun usesArtEmbeddedInTheAudioWhenThereIsNoImage() =
        runTest(UnconfinedTestDispatcher()) {
            val mp3 = silentMp3(root.resolve("Dune/1.mp3"))
            val image = png(root.resolve("elsewhere/pic.png"), 30, 30)
            val file = AudioFileIO.read(mp3.toFile())
            file.tagOrCreateAndSetDefault.setField(
                ArtworkFactory.createArtworkFromFile(image.toFile()),
            )
            file.commit()
            val art = assertNotNull(store().load(book(), 256))
            assertEquals(30, art.width)
        }

    @Test
    fun aChosenImageBeatsTheBooksOwnArtAndLeavesTheLibraryUntouched() =
        runTest(UnconfinedTestDispatcher()) {
            silentMp3(root.resolve("Dune/1.mp3"))
            png(root.resolve("Dune/cover.png"), 40, 40)
            val mine = png(Files.createTempDirectory("mine").resolve("pic.png"), 10, 10)
            val store = store()
            store.setCustomArt("id1", mine.toString())
            assertEquals(10, assertNotNull(store.load(book(), 256)).width)
            assertTrue(Files.exists(mine), "the original is kept")
            assertEquals(
                listOf("cover.png", "1.mp3").sorted(),
                Files.list(root.resolve("Dune")).use { s ->
                    s.map { it.fileName.toString() }.toList().sorted()
                },
            )
        }

    @Test
    fun clearingTheChosenImageGoesBackToTheBooksOwn() =
        runTest(UnconfinedTestDispatcher()) {
            silentMp3(root.resolve("Dune/1.mp3"))
            png(root.resolve("Dune/cover.png"), 40, 40)
            val store = store()
            store.setCustomArt(
                "id1",
                png(Files.createTempDirectory("m").resolve("p.png"), 10, 10).toString(),
            )
            store.clearCustomArt("id1")
            assertEquals(40, assertNotNull(store.load(book(), 256)).width)
        }

    @Test
    fun choosingAgainReplacesThePreviousChoice() =
        runTest(UnconfinedTestDispatcher()) {
            silentMp3(root.resolve("Dune/1.mp3"))
            val store = store()
            val dir = Files.createTempDirectory("again")
            store.setCustomArt("id1", png(dir.resolve("a.png"), 10, 10).toString())
            store.setCustomArt("id1", png(dir.resolve("b.jpg"), 20, 20).toString())
            assertEquals(20, assertNotNull(store.load(book(), 256)).width)
            assertEquals(1, Files.list(covers).use { it.count() })
        }

    @Test
    fun bigImagesAreScaledDownToWhatIsNeeded() =
        runTest(UnconfinedTestDispatcher()) {
            silentMp3(root.resolve("Dune/1.mp3"))
            png(root.resolve("Dune/cover.png"), 2000, 1000)
            val art = assertNotNull(store().load(book(), 256))
            assertEquals(256, art.width)
            assertEquals(128, art.height)
        }

    @Test
    fun smallImagesAreNotEnlarged() =
        runTest(UnconfinedTestDispatcher()) {
            silentMp3(root.resolve("Dune/1.mp3"))
            png(root.resolve("Dune/cover.png"), 64, 64)
            assertEquals(64, assertNotNull(store().load(book(), 1024)).width)
        }

    @Test
    fun aFileThatIsNotAnImageIsRefusedAndNothingIsSaved() =
        runTest(UnconfinedTestDispatcher()) {
            val notes = Files.createTempDirectory("notes").resolve("notes.txt")
            Files.writeString(notes, "not an image")
            assertFailsWith<ArtException> { store().setCustomArt("id1", notes.toString()) }
            assertTrue(!Files.exists(covers) || Files.list(covers).use { it.count() } == 0L)
        }

    @Test
    fun aMissingFileIsRefusedWithAMessage() =
        runTest(UnconfinedTestDispatcher()) {
            val error =
                assertFailsWith<ArtException> {
                    store().setCustomArt(
                        "id1",
                        root.resolve("gone.png").toString(),
                    )
                }
            assertTrue(error.message!!.contains("gone.png"))
        }

    @Test
    fun changingArtBumpsTheVersionSoScreensReload() =
        runTest(UnconfinedTestDispatcher()) {
            val store = store()
            val before = store.version.value
            store.setCustomArt(
                "id1",
                png(Files.createTempDirectory("v").resolve("p.png")).toString(),
            )
            store.clearCustomArt("id1")
            assertEquals(before + 2, store.version.value)
        }

    @Test
    fun repeatedLoadsComeFromTheCache() =
        runTest(UnconfinedTestDispatcher()) {
            silentMp3(root.resolve("Dune/1.mp3"))
            png(root.resolve("Dune/cover.png"))
            val store = store()
            assertSame(store.load(book(), 256), store.load(book(), 256))
        }
}

/** A tiny valid MP3 (a hundred silent frames), enough for jaudiotagger to read and tag. */
private fun silentMp3(path: Path): Path {
    val frame = ByteArray(417)
    frame[0] = 0xFF.toByte()
    frame[1] = 0xFB.toByte()
    frame[2] = 0x90.toByte()
    Files.createDirectories(path.parent)
    Files.write(path, ByteArray(100 * 417) { frame[it % 417] })
    return path
}
