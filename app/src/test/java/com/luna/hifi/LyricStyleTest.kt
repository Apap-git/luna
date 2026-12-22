package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricStyleTest {
    @Test
    fun defaultsAreAlreadyValid() {
        assertEquals(LyricStyle(), LyricStyle().coerced())
    }

    @Test
    fun clampsOutOfRangeValues() {
        val style = LyricStyle(sizeSp = 99f, weight = 1000, lineHeight = 0.2f, letterSpacingEm = 5f).coerced()

        assertEquals(LyricStyle.MAX_SIZE_SP, style.sizeSp, 0f)
        assertEquals(LyricStyle.MAX_WEIGHT, style.weight)
        assertEquals(LyricStyle.MIN_LINE_HEIGHT, style.lineHeight, 0f)
        assertEquals(LyricStyle.MAX_SPACING_EM, style.letterSpacingEm, 0f)
    }

    @Test
    fun snapsWeightToWholeHundreds() {
        assertEquals(500, LyricStyle(weight = 520).coerced().weight)
        assertEquals(600, LyricStyle(weight = 550).coerced().weight)
        assertEquals(300, LyricStyle(weight = 100).coerced().weight)
    }

    @Test
    fun everyButtonWeightSurvivesCoercion() {
        LyricStyle.WEIGHTS.forEach { assertEquals(it, LyricStyle(weight = it).coerced().weight) }
    }

    @Test
    fun defaultColourIsReadableWhite() {
        assertEquals(LyricStyle.DEFAULT_COLOR, LyricStyle().coerced().colorArgb)
    }

    @Test
    fun tooDarkColourIsLifted() {
        val style = LyricStyle(colorArgb = 0xFF000000.toInt()).coerced()

        assertEquals(ColorMath.ensureReadable(0xFF000000.toInt()), style.colorArgb)
    }
}
