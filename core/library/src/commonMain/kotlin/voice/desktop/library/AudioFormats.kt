package voice.desktop.library

/** Audio file extensions the library scanner accepts. DRM formats are excluded. */
public object AudioFormats {
    public val extensions: Set<String> =
        setOf("m4b", "m4a", "mp3", "ogg", "opus", "flac", "wav", "aac")

    public fun isAudio(fileName: String): Boolean =
        fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase() in extensions
}
