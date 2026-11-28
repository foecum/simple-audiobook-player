package sap.desktop.playback

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PcmLevelsTest {
    private fun pcm(vararg seconds: Pair<Int, Short>) =
        seconds
            .fold(
                ByteBuffer
                    .allocate(
                        seconds.sumOf {
                            it.first * 2
                        },
                    ).order(ByteOrder.LITTLE_ENDIAN),
            ) { buf, (n, amp) ->
                repeat(n) { buf.putShort((amp * sin(it * 0.3)).toInt().toShort()) }
                buf
            }.array()

    private fun levels(
        data: ByteArray,
        perSecond: Int = 100,
    ) = PcmLevels.fromStream(ByteArrayInputStream(data), perSecond).map { it.toInt() and 0xFF }

    @Test
    fun silenceIsLevelZero() {
        assertEquals(listOf(0, 0), levels(ByteArray(400)))
    }

    @Test
    fun oneLevelPerSecondOfSamples() {
        assertEquals(3, levels(pcm(100 to 1000, 100 to 1000, 100 to 1000)).size)
    }

    @Test
    fun aPartialLastSecondGetsItsOwnLevel() {
        assertEquals(3, levels(pcm(100 to 1000, 100 to 1000, 30 to 1000)).size)
    }

    @Test
    fun louderAudioGivesHigherLevels() {
        val (quiet, loud) = levels(pcm(100 to 1000, 100 to 20_000))
        assertTrue(loud > quiet, "$quiet vs $loud")
    }

    @Test
    fun levelsAreOrderedWithLoudness() {
        val result = levels(pcm(100 to 100, 100 to 1_000, 100 to 8_000, 100 to 30_000))
        assertEquals(result.sorted(), result)
    }

    @Test
    fun fullScaleIsTheTopLevelAndSilenceTheBottom() {
        assertEquals(255, PcmLevels.level(1.0).toInt() and 0xFF)
        assertEquals(0, PcmLevels.level(0.0).toInt())
        assertEquals(255, PcmLevels.level(5.0).toInt() and 0xFF)
    }

    @Test
    fun emptyInputGivesNoLevels() {
        assertEquals(emptyList(), levels(ByteArray(0)))
    }

    @Test
    fun anOddTrailingByteIsIgnored() {
        assertEquals(1, levels(pcm(100 to 1000) + byteArrayOf(7)).size)
    }

    @Test
    fun fitCutsOrPadsToTheWantedLength() {
        assertEquals(listOf<Byte>(1, 2), PcmLevels.fit(byteArrayOf(1, 2, 3), 2).toList())
        assertEquals(listOf<Byte>(1, 2, 0, 0), PcmLevels.fit(byteArrayOf(1, 2), 4).toList())
    }
}
