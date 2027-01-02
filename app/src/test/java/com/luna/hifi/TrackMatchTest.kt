package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMatchTest {
    private fun song(artist: String, title: String, ms: Long = 200_000) = Candidate(artist, title, "", ms, "")

    @Test fun cleansMessyName() {
        assertTrue(TrackMatch.isMessy(UNKNOWN_ARTIST, "01_Kino_-_Kukushka_(muzmo.ru)"))
        assertEquals("Kino" to "Kukushka", TrackMatch.clean(UNKNOWN_ARTIST, "01_Kino_-_Kukushka_(muzmo.ru)"))
        assertFalse(TrackMatch.isMessy("Ariana Grande", "7 Rings"))
    }

    @Test fun cyrillicMatchesLatin() {
        assertEquals(Match.SURE, TrackMatch.rate("Кино", "Кукушка", 200_000, song("Kino", "Kukushka")))
    }

    @Test fun versionsAreNotMixed() {
        assertEquals(Match.NONE, TrackMatch.rate("Kino", "Kukushka (Remix)", 200_000, song("Kino", "Kukushka")))
    }

    @Test fun durationDecides() {
        assertEquals(Match.MAYBE, TrackMatch.rate("Kino", "Kukushka", 206_000, song("Kino", "Kukushka")))
        assertEquals(Match.NONE, TrackMatch.rate("Kino", "Kukushka", 260_000, song("Kino", "Kukushka")))
    }
}
