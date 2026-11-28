package sap.desktop.library

/** File extensions the library scanner accepts. DRM formats are excluded. */
public object AudioFormats {
    public val extensions: Set<String> =
        setOf("m4b", "m4a", "mp3", "ogg", "opus", "flac", "wav", "aac")

    public val imageExtensions: Set<String> = setOf("jpg", "jpeg", "png", "webp")

    public fun isAudio(fileName: String): Boolean = extensionOf(fileName) in extensions

    public fun isImage(fileName: String): Boolean = extensionOf(fileName) in imageExtensions

    internal fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
}
