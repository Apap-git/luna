package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Test

class TextFixTest {
    @Test fun decodes() = assertEquals("[COVER] Song", decodeTrackName("%5BCOVER%5D+Song"))
    @Test fun keepsPlus() = assertEquals("Above + Beyond", decodeTrackName("Above + Beyond"))
    @Test fun keepsBroken() = assertEquals("%5B 100%", decodeTrackName("%5B 100%"))
    @Test fun translationFilter() {
        assertEquals(true, needsTranslation("We like to party"))
        assertEquals(false, needsTranslation("Это чёрный AMG"))
        assertEquals(false, needsTranslation("♪"))
    }

    @Test fun formats() {
        assertEquals("FLAC", formatLabel("audio/x-flac"))
        assertEquals("MP3", formatLabel("audio/mpeg"))
        assertEquals("DSD", formatLabel("audio/x-dsf"))
        org.junit.Assert.assertTrue(isLosslessFormat(formatLabel("audio/x-wav")))
        org.junit.Assert.assertFalse(isLosslessFormat(formatLabel("audio/mpeg")))
    }
}
