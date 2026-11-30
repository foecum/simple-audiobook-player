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
}
