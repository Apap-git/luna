package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsFileTest {
    @Test fun blockStyle() {
        val yaml = "version: '1.0'\nlines:\n- text: la di\n  start_ms: 1000\n  words:\n  - text: 'la '\n    start_ms: 1000\n    end_ms: 1400\n  - text: di\n    start_ms: 1500\n    end_ms: 2000\n  end_ms: 2000\nplain: x\n"
        val words = LrcParser.parse(LyricsFile.toEnhancedLrc(yaml)!!).single().words
        assertEquals(listOf(LyricWord(1000, 1400, "la"), LyricWord(1500, 2000, "di")), words)
    }

    @Test fun flowStyleMergesSyllables() {
        val yaml = "lines:\n  - text: hello\n    start_ms: 0\n    words:\n      - {text: hel, start_ms: 0, end_ms: 300}\n      - {text: 'lo', start_ms: 300, end_ms: 600}\n"
        assertEquals(listOf(LyricWord(0, 600, "hello")), LrcParser.parse(LyricsFile.toEnhancedLrc(yaml)!!).single().words)
    }

    @Test fun lineOnlyIsIgnored() = assertNull(LyricsFile.toEnhancedLrc("lines:\n- text: a\n  start_ms: 1\n"))
}
