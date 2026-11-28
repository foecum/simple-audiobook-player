package sap.desktop.library

/** Chooses a cover image among the image files in a folder. */
public object CoverPicker {
    private val preferredStems = listOf("cover", "folder", "front", "album")

    /** Returns one of [imageFiles], preferring conventional cover names, or null if empty. */
    public fun pick(imageFiles: List<String>): String? {
        val sorted = imageFiles.filter { AudioFormats.isImage(it) }.sortedWith(NaturalOrder)
        for (stem in preferredStems) {
            sorted
                .firstOrNull { it.substringBeforeLast('.').lowercase() == stem }
                ?.let { return it }
        }
        return sorted.firstOrNull()
    }
}
