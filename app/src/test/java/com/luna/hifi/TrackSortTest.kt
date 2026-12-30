package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackSortTest {
    private data class Track(
        override val title: String,
        override val artist: String = "A",
        override val album: String = "A",
        override val durationMs: Long = 0L,
        override val dateAdded: Long = 0L
    ) : SortableTrack

    private fun titles(tracks: List<Track>, sort: TrackSort, descending: Boolean) =
        sortTracks(tracks, sort, descending).map { it.title }

    @Test
    fun titleIgnoresCaseAndKeepsYoNextToYe() {
        val tracks = listOf(Track("яблоко"), Track("ель"), Track("Арбуз"), Track("Ёлка"))
        assertEquals(listOf("Арбуз", "Ёлка", "ель", "яблоко"), titles(tracks, TrackSort.TITLE, false))
    }

    @Test
    fun dateShowsNewestFirstByDefault() {
        val tracks = listOf(Track("old", dateAdded = 1), Track("new", dateAdded = 3), Track("mid", dateAdded = 2))
        assertEquals(listOf("new", "mid", "old"), titles(tracks, TrackSort.DATE, TrackSort.DATE.descendingByDefault))
    }

    @Test
    fun durationCanBeReversed() {
        val tracks = listOf(Track("long", durationMs = 300), Track("short", durationMs = 100))
        assertEquals(listOf("short", "long"), titles(tracks, TrackSort.DURATION, false))
        assertEquals(listOf("long", "short"), titles(tracks, TrackSort.DURATION, true))
    }

    @Test
    fun unknownArtistStaysAtTheEndInBothDirections() {
        val tracks = listOf(Track("x", artist = UNKNOWN_ARTIST), Track("m", artist = "Muse"), Track("n", artist = "Nirvana"))
        assertEquals(listOf("m", "n", "x"), titles(tracks, TrackSort.ARTIST, false))
        assertEquals(listOf("n", "m", "x"), titles(tracks, TrackSort.ARTIST, true))
    }

    @Test
    fun sameArtistIsOrderedByTitle() {
        val tracks = listOf(Track("Dive", artist = "Nirvana"), Track("About a Girl", artist = "Nirvana"))
        assertEquals(listOf("About a Girl", "Dive"), titles(tracks, TrackSort.ARTIST, true))
    }
}
