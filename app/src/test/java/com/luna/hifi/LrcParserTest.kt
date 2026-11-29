package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserTest {
    @Test
    fun parsesAndSortsTimestampedLines() {
        val parsed = LrcParser.parse("""
            [00:02.50]second line
            [00:01.00]first line
        """.trimIndent())

        assertEquals(2, parsed.size)
        assertEquals(LyricLine(1_000L, "first line"), parsed[0])
        assertEquals(LyricLine(2_500L, "second line"), parsed[1])
    }

    @Test
    fun expandsMultipleTimestampsForOneLine() {
        val parsed = LrcParser.parse("[00:01.2][00:03.45]repeat")

        assertEquals(listOf(1_200L, 3_450L), parsed.map { it.timeMs })
        assertEquals(listOf("repeat", "repeat"), parsed.map { it.text })
    }

    @Test
    fun ignoresMetadataAndHandlesMillisecondPrecision() {
        val parsed = LrcParser.parse("""
            [ar:Artist]
            [00:00.123]start
        """.trimIndent())

        assertEquals(1, parsed.size)
        assertEquals(123L, parsed.single().timeMs)
        assertEquals("start", parsed.single().text)
    }

    @Test
    fun appliesPositiveOffsetAsEarlierTimestamps() {
        val parsed = LrcParser.parse("""
            [offset:+500]
            [00:02.00]line
        """.trimIndent())

        assertEquals(1_500L, parsed.single().timeMs)
    }

    @Test
    fun offsetNeverProducesNegativeTime() {
        val parsed = LrcParser.parse("[offset:5000]\n[00:01.00]early")
        assertEquals(0L, parsed.single().timeMs)
    }

    @Test
    fun keepsInstrumentalGapsAsBlankLines() {
        val parsed = LrcParser.parse("[00:10.00]")
        assertEquals(LyricLine(10_000L, ""), parsed.single())
    }
}
