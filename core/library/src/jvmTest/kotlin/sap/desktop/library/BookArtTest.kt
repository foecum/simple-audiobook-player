package sap.desktop.library

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.images.ArtworkFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookArtTest {
    private val root: Path = Files.createTempDirectory("book-art")

    @AfterTest
    fun cleanUp() {
        root.toFile().deleteRecursively()
    }

    private fun png(path: Path): ByteArray {
        val bytes = ByteArray(32) { it.toByte() }
        Files.createDirectories(path.parent)
        Files.write(path, bytes)
        return bytes
    }

    private fun embed(
        mp3: Path,
        bytes: ByteArray,
    ) {
        val image = root.resolve("embedded-source.jpg")
        Files.write(image, bytes)
        val file = AudioFileIO.read(mp3.toFile())
        val tag = file.tagOrCreateAndSetDefault
        tag.setField(ArtworkFactory.createArtworkFromFile(image.toFile()))
        file.commit()
    }

    @Test
    fun folderCoverPrefersConventionalNames() {
        AudioFixtures.mp3(root.resolve("Dune/1.mp3"))
        png(root.resolve("Dune/zzz.png"))
        png(root.resolve("Dune/cover.jpg"))
        assertEquals("cover.jpg", BookArt.folderCover(root, "Dune")?.fileName.toString())
    }

    @Test
    fun aSingleFileBookUsesTheImageBesideIt() {
        AudioFixtures.mp3(root.resolve("Mix/Big.mp3"))
        png(root.resolve("Mix/folder.png"))
        assertEquals("folder.png", BookArt.folderCover(root, "Mix/Big.mp3")?.fileName.toString())
    }

    @Test
    fun noImageMeansNoFolderCover() {
        AudioFixtures.mp3(root.resolve("Dune/1.mp3"))
        assertNull(BookArt.folderCover(root, "Dune"))
        assertNull(BookArt.folderCover(root, "Missing"))
    }

    @Test
    fun readsArtEmbeddedInTheFirstAudioFile() {
        val mp3 = AudioFixtures.mp3(root.resolve("Dune/1.mp3"))
        AudioFixtures.mp3(root.resolve("Dune/2.mp3"))
        val bytes = ByteArray(40) { (it * 3).toByte() }
        embed(mp3, bytes)
        assertContentEquals(bytes, BookArt.embedded(root, "Dune"))
    }

    @Test
    fun noEmbeddedArtGivesNull() {
        AudioFixtures.mp3(root.resolve("Dune/1.mp3"))
        assertNull(BookArt.embedded(root, "Dune"))
        assertNull(BookArt.embedded(root, "Missing"))
    }

    @Test
    fun unreadableAudioGivesNull() {
        AudioFixtures.corrupt(root.resolve("Bad/1.mp3"))
        assertNull(BookArt.embedded(root, "Bad"))
    }
}
