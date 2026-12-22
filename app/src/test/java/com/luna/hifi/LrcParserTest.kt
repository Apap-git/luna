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

    @Test
    fun plainLinesHaveNoWords() {
        val parsed = LrcParser.parse("[00:01.00]just text")
        assertEquals(emptyList<LyricWord>(), parsed.single().words)
    }

    @Test
    fun parsesWordLevelTimestamps() {
        val parsed = LrcParser.parse("[00:12.00]<00:12.00>Hello <00:12.50>big <00:13.10>world <00:14.00>")

        val line = parsed.single()
        assertEquals(12_000L, line.timeMs)
        assertEquals("Hello big world", line.text)
        assertEquals(
            listOf(
                LyricWord(12_000L, 12_500L, "Hello"),
                LyricWord(12_500L, 13_100L, "big"),
                LyricWord(13_100L, 14_000L, "world")
            ),
            line.words
        )
    }

    @Test
    fun lastWordWithoutClosingTagHasUnknownEnd() {
        val line = LrcParser.parse("[00:01.00]<00:01.00>Hi <00:01.40>there").single()

        assertEquals(LyricWord(1_400L, 1_400L, "there"), line.words.last())
    }

    @Test
    fun joinsSyllablesIntoOneWord() {
        val line = LrcParser.parse("[00:01.00]<00:01.00>Hel<00:01.20>lo <00:01.50>you <00:02.00>").single()

        assertEquals(listOf("Hello", "you"), line.words.map { it.text })
        assertEquals(LyricWord(1_000L, 1_500L, "Hello"), line.words[0])
    }

    @Test
    fun wordTimesFollowTheOffsetTag() {
        val line = LrcParser.parse("[offset:+500]\n[00:02.00]<00:02.00>one <00:02.40>two <00:03.00>").single()

        assertEquals(1_500L, line.timeMs)
        assertEquals(1_500L, line.words.first().startMs)
        assertEquals(2_500L, line.words.last().endMs)
    }

    @Test
    fun repeatedTimestampsDropWordTimings() {
        val parsed = LrcParser.parse("[00:01.00][00:09.00]<00:01.00>again <00:02.00>")

        assertEquals(2, parsed.size)
        assertEquals("again", parsed[0].text)
        assertEquals(emptyList<LyricWord>(), parsed[0].words)
    }
}
