package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {
    private val white = 0xFFFFFFFF.toInt()
    private val lime = 0xFFB8F045.toInt()

    @Test
    fun convertsPrimaryColours() {
        assertEquals(0xFFFF0000.toInt(), ColorMath.hsvToArgb(0f, 1f, 1f))
        assertEquals(0xFF00FF00.toInt(), ColorMath.hsvToArgb(120f, 1f, 1f))
        assertEquals(0xFF0000FF.toInt(), ColorMath.hsvToArgb(240f, 1f, 1f))
        assertEquals(white, ColorMath.hsvToArgb(77f, 0f, 1f))
    }

    @Test
    fun hsvRoundTripKeepsTheColour() {
        listOf(lime, white, 0xFF3366CC.toInt(), 0xFFFF00FF.toInt(), 0xFF808080.toInt()).forEach { color ->
            val (h, s, v) = ColorMath.argbToHsv(color).toList()
            assertEquals(color, ColorMath.hsvToArgb(h, s, v))
        }
    }

    @Test
    fun formatsAndParsesHex() {
        assertEquals("#B8F045", ColorMath.toHex(lime))
        assertEquals("#00000A", ColorMath.toHex(0xFF00000A.toInt()))
        assertEquals(lime, ColorMath.parseHex("#b8f045"))
        assertEquals(lime, ColorMath.parseHex("  B8F045 "))
        assertEquals(null, ColorMath.parseHex("#B8F04"))
        assertEquals(null, ColorMath.parseHex("#GGGGGG"))
        assertEquals(null, ColorMath.parseHex("+12345"))
    }

    @Test
    fun darkColoursAreLiftedUntilReadable() {
        listOf(0xFF000000.toInt(), 0xFF0000FF.toInt(), 0xFF200000.toInt()).forEach { dark ->
            val lifted = ColorMath.ensureReadable(dark)
            val r = (lifted shr 16) and 0xFF
            val g = (lifted shr 8) and 0xFF
            val b = lifted and 0xFF
            assertTrue(ColorMath.luminance(r, g, b) >= ColorMath.MIN_LUMINANCE)
            assertEquals(lifted, ColorMath.ensureReadable(lifted))
        }
    }

    @Test
    fun brightColoursAreLeftAloneAndBecomeOpaque() {
        assertEquals(lime, ColorMath.ensureReadable(lime))
        assertEquals(lime, ColorMath.ensureReadable(0x00B8F045))
    }
}
