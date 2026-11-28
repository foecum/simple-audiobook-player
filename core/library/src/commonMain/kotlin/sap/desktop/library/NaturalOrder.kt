package sap.desktop.library

/** Case-insensitive "natural" file-name order: `2.mp3` sorts before `10.mp3`. */
public object NaturalOrder : Comparator<String> {
    private val chunk = Regex("\\d+|\\D+")

    override fun compare(
        a: String,
        b: String,
    ): Int {
        val left = chunk.findAll(a).map { it.value }.toList()
        val right = chunk.findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(left.size, right.size)) {
            val result = compareChunk(left[i], right[i])
            if (result != 0) return result
        }
        return left.size.compareTo(right.size).takeIf { it != 0 } ?: a.compareTo(b)
    }

    private fun compareChunk(
        a: String,
        b: String,
    ): Int {
        val bothNumbers = a[0].isDigit() && b[0].isDigit()
        if (!bothNumbers) return a.lowercase().compareTo(b.lowercase())
        val x = a.trimStart('0')
        val y = b.trimStart('0')
        return x.length.compareTo(y.length).takeIf { it != 0 } ?: x.compareTo(y)
    }
}
