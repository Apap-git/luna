package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** Эталон снят с fpcalc 1.5.1 на этом же сигнале. */
class ChromaprintTest {
    private val pcm = ShortArray(11025 * 15) { i ->
        val s = i / 5512
        val f = 220 + (s * 137) % 1500
        val g = 330 + (s * 251) % 2100
        (sin(2 * PI * f * i / 11025) * 9000 + sin(2 * PI * g * i / 11025) * 7000).toInt().toShort()
    }

    @Test fun matchesFpcalc() {
        assertEquals(
            "AQAAZMsiJQoTJgmeC4tOHT_e40F-6MSzFI2fQNODHM-OX0mwJzr4ZJjSHT3OI3H-IcaeF-ATPeCTqAV-JHH2Io0fPMulCP-OH_iGU8SnxEnQJjmae8QTjAehHHXSC820H39QFF_QPCj-4RmeHPBX_EeO5FmOWk0wZWEfsLwx-PiOH1r2BWWmLWLwvHhwGkd3ocmW5zj043nwjMSb4MKNo-7hZgjXI8LBXMUUPlJwHn3Q1Cby5UhOM3ia4sGVByeNp1Fg7UPiiwHAgFEYCkgIYsgqIolwBFBSsBCCAUGIcAIARISDlCBFOACFCGacYc4gpBwgjjCCwBMKKQgY9YgAUDBilHJikGENEioYIJABRhBCAA",
            Chromaprint.compress(Chromaprint.raw(pcm))
        )
    }
}
