package com.luna.hifi

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagWriterTest {
    private val audio = byteArrayOf(-1, -5, -112, 0, 1, 2, 3, 4, 5, 6, 7, 8)

    @Test fun rewritingOwnMp3TagIsStable() {
        val (old, new) = TagWriter.headers(audio.inputStream(), "mp3", "Кукушка", "Кино", null)!!
        assertArrayEquals(ByteArray(0), old)
        val (second, same) = TagWriter.headers((new + audio).inputStream(), "mp3", "Кукушка", "Кино", null)!!
        assertArrayEquals(new, second)
        assertArrayEquals(new, same)
    }

    @Test fun leavesStrangeFilesAlone() {
        assertNull(TagWriter.headers(audio.inputStream(), "flac", "a", "b", null))
        assertNull(TagWriter.headers(audio.inputStream(), "m4a", "a", "b", null))
    }
}
