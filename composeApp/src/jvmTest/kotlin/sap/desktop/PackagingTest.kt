package sap.desktop

import sap.desktop.platform.WindowClass
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The packaging files agree with each other and with the build. */
class PackagingTest {
    private val packaging = File("../packaging")
    private val entryFile = File(packaging, "simple-audiobook-player.desktop")
    private val entry: Map<String, String> =
        entryFile
            .readLines()
            .filter { '=' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
    private val build = File("build.gradle.kts").readText()

    private fun gradleValue(key: String) =
        assertNotNull(Regex("$key = \"([^\"]+)\"").find(build), "$key in build.gradle.kts")
            .groupValues[1]

    @Test
    fun theMenuEntryHasWhatMenusNeed() {
        assertEquals("Application", entry["Type"])
        assertEquals("Simple Audiobook Player", entry["Name"])
        assertEquals("false", entry["Terminal"])
        val categories = entry.getValue("Categories").split(';').filter { it.isNotEmpty() }
        assertTrue(categories.containsAll(listOf("AudioVideo", "Audio", "Player")))
        assertTrue(entry.getValue("Categories").endsWith(";"), "lists end with a semicolon")
    }

    @Test
    fun theEntryLaunchesAndShowsTheInstalledPackage() {
        val name = gradleValue("packageName")
        assertEquals(name, entry["Exec"])
        assertEquals(name, entry["Icon"])
        assertTrue(
            File(packaging, "icons/$name-512.png").isFile,
            "the icon the build and AppDir use",
        )
    }

    @Test
    fun theEntryNamesTheWindowClassTheAppSets() {
        assertEquals(WindowClass.NAME, entry["StartupWMClass"])
        assertEquals(gradleValue("packageName"), WindowClass.NAME)
    }

    @Test
    fun appRunStartsTheBundledLauncher() {
        val appRun = File(packaging, "AppRun")
        assertTrue(appRun.canExecute(), "AppRun must be executable")
        assertTrue(appRun.readText().contains("bin/${gradleValue("packageName")}"))
    }

    @Test
    fun theEntryPassesTheFreedesktopValidator() {
        val validator =
            try {
                ProcessBuilder(
                    "desktop-file-validate",
                    entryFile.path,
                ).redirectErrorStream(true).start()
            } catch (e: IOException) {
                println("desktop-file-validate is not installed (${e.message}); skipped")
                return
            }
        val output = validator.inputStream.bufferedReader().readText()
        assertEquals(0, validator.waitFor(), output)
    }

    private val pngSignature =
        byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())

    private fun startsWithPng(
        bytes: ByteArray,
        at: Int,
    ) = pngSignature.indices.all { bytes[at + it] == pngSignature[it] }

    @Test
    fun theWindowsIconHoldsPngImagesOfSixSizes() {
        val ico = File(packaging, "icons/simple-audiobook-player.ico").readBytes()
        val buffer =
            java.nio.ByteBuffer
                .wrap(ico)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals(0, buffer.getShort(0).toInt())
        assertEquals(1, buffer.getShort(2).toInt(), "type 1 is an icon")
        val count = buffer.getShort(4).toInt()
        assertEquals(6, count)
        repeat(count) { i ->
            val entry = 6 + 16 * i
            val size = buffer.getInt(entry + 8)
            val offset = buffer.getInt(entry + 12)
            assertTrue(startsWithPng(ico, offset), "image $i is a PNG")
            assertTrue(offset + size <= ico.size, "image $i fits in the file")
        }
    }

    @Test
    fun theMacIconIsAWellFormedIcnsFile() {
        val icns = File(packaging, "icons/simple-audiobook-player.icns").readBytes()
        val buffer = java.nio.ByteBuffer.wrap(icns) // big-endian
        assertEquals("icns", String(icns, 0, 4))
        assertEquals(icns.size, buffer.getInt(4), "the header length is the file length")
        var at = 8
        val types = mutableListOf<String>()
        while (at < icns.size) {
            types += String(icns, at, 4)
            val length = buffer.getInt(at + 4)
            assertTrue(startsWithPng(icns, at + 8), "${types.last()} is a PNG")
            at += length
        }
        assertEquals(icns.size, at, "the entries fill the file exactly")
        assertTrue(types.containsAll(listOf("ic07", "ic08", "ic09")), "128, 256 and 512 px")
    }

    @Test
    fun theBuildUsesTheIconFilesForMacAndWindows() {
        assertTrue(
            build.contains(
                "iconFile.set(project.file(\"../packaging/icons/simple-audiobook-player.icns\"))",
            ),
        )
        assertTrue(
            build.contains(
                "iconFile.set(project.file(\"../packaging/icons/simple-audiobook-player.ico\"))",
            ),
        )
    }
}
