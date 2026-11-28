package sap.desktop.platform

import java.nio.file.Path
import java.nio.file.Paths

/** Where the app keeps its files, following each platform's convention. */
internal object AppPaths {
    private const val DIR_NAME = "simple-audiobook-player"

    fun configDir(): Path =
        when {
            isWindows() -> base("APPDATA", "AppData/Roaming")
            isMac() -> home().resolve("Library/Application Support")
            else -> base("XDG_CONFIG_HOME", ".config")
        }.resolve(DIR_NAME)

    fun dataDir(): Path =
        when {
            isWindows() -> base("LOCALAPPDATA", "AppData/Local")
            isMac() -> home().resolve("Library/Application Support")
            else -> base("XDG_DATA_HOME", ".local/share")
        }.resolve(DIR_NAME)

    private fun base(
        envVar: String,
        fallback: String,
    ): Path {
        val configured = System.getenv(envVar)
        return if (configured.isNullOrBlank()) home().resolve(fallback) else Paths.get(configured)
    }

    private fun home(): Path = Paths.get(System.getProperty("user.home"))

    private fun osName(): String = System.getProperty("os.name").lowercase()

    private fun isWindows() = osName().startsWith("windows")

    private fun isMac() = osName().startsWith("mac")
}
