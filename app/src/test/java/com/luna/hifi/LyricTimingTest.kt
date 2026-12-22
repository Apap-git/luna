package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricTimingTest {
    private fun lines(vararg pairs: Pair<Long, String>) = pairs.map { LyricLine(it.first, it.second) }

    @Test
    fun estimatedWordsStayInsideTheirLine() {
        val timed = LyricTiming.build(lines(1_000L to "one two three", 5_000L to "next line"), 10_000L)

        val first = timed[0]
        assertTrue(first.estimated)
        assertEquals(listOf("one", "two", "three"), first.words.map { it.text })
        assertTrue(first.words.first().startMs == 1_000L)
        assertTrue("last word must finish before the next line starts", first.endMs < 5_000L)
        // слова идут подряд и не перекрываются
        first.words.zipWithNext().forEach { (a, b) -> assertTrue(a.endMs <= b.startMs) }
    }

    @Test
    fun longerWordsGetMoreTime() {
        val timed = LyricTiming.build(lines(0L to "a extraordinary", 10_000L to "x"), 20_000L)

        val (short, long) = timed[0].words
        assertTrue(long.endMs - long.startMs > short.endMs - short.startMs)
    }

    @Test
    fun wordsAreNotStretchedAcrossALongPause() {
        // до следующей строки 30 секунд, но три слова не могут «петься» полминуты
        val timed = LyricTiming.build(lines(0L to "just three words", 30_000L to "after"), 40_000L)

        assertTrue(timed[0].endMs < 5_000L)
    }

    @Test
    fun denseLinesFillTheirWindow() {
        // 400 мс на длинную строку: слова сжимаются, но всё равно успевают до следующей строки
        val timed = LyricTiming.build(lines(0L to "a very long line of words here", 400L to "next"), 5_000L)

        assertTrue(timed[0].endMs in 1L..399L)
    }

    @Test
    fun blankLinesHaveNoWords() {
        val timed = LyricTiming.build(lines(0L to "", 8_000L to "sing"), 20_000L)

        assertEquals(emptyList<LyricWord>(), timed[0].words)
        assertEquals(0L, timed[0].endMs)
    }

    @Test
    fun lastLineUsesTrackDuration() {
        val timed = LyricTiming.build(lines(0L to "only line"), 3_000L)

        assertTrue(timed.single().endMs <= 3_000L)
    }

    @Test
    fun realWordTimingsAreKept() {
        val parsed = LrcParser.parse("[00:01.00]<00:01.00>ab <00:01.40>cd <00:02.00>\n[00:05.00]next")
        val timed = LyricTiming.build(parsed, 10_000L)

        assertEquals(false, timed[0].estimated)
        assertEquals(2_000L, timed[0].endMs)
        assertEquals(LyricWord(1_400L, 2_000L, "cd"), timed[0].words[1])
    }

    @Test
    fun unknownLastWordEndIsEstimated() {
        val parsed = LrcParser.parse("[00:01.00]<00:01.00>ab <00:01.40>cd\n[00:05.00]next")
        val timed = LyricTiming.build(parsed, 10_000L)

        val last = timed[0].words.last()
        assertTrue(last.endMs > last.startMs)
        assertTrue(last.endMs < 5_000L)
    }

    @Test
    fun activeLineFollowsPositionAndIsMinusOneBeforeTheFirstLine() {
        val timed = LyricTiming.build(lines(1_000L to "a", 3_000L to "b", 6_000L to "c"), 10_000L)

        assertEquals(-1, LyricTiming.activeLine(timed, 500L))
        assertEquals(0, LyricTiming.activeLine(timed, 1_000L))
        assertEquals(0, LyricTiming.activeLine(timed, 2_999L))
        assertEquals(1, LyricTiming.activeLine(timed, 3_000L))
        assertEquals(2, LyricTiming.activeLine(timed, 9_000L))
    }

    @Test
    fun activeLineWaitsForTheLastWordToFinish() {
        // слово «two» по меткам допевается до 3.40 с, хотя следующая строка уже началась в 3.00
        val parsed = LrcParser.parse("[00:01.00]<00:01.00>one <00:02.00>two <00:03.40>\n[00:03.00]<00:03.00>next <00:04.00>")
        val timed = LyricTiming.build(parsed, 10_000L)

        assertEquals(0, LyricTiming.activeLine(timed, 3_200L))
        assertEquals(1, LyricTiming.activeLine(timed, 3_400L))
    }

    @Test
    fun wordProgressGoesFromZeroToOne() {
        val word = LyricWord(1_000L, 2_000L, "w")

        assertEquals(0f, LyricTiming.wordProgress(word, 900L), 0f)
        assertEquals(0f, LyricTiming.wordProgress(word, 1_000L), 0f)
        assertEquals(0.5f, LyricTiming.wordProgress(word, 1_500L), 0.0001f)
        assertEquals(1f, LyricTiming.wordProgress(word, 2_000L), 0f)
        assertEquals(1f, LyricTiming.wordProgress(LyricWord(500L, 500L, "w"), 600L), 0f)
    }
}
