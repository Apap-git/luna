package com.luna.hifi

import android.content.Context
import android.media.audiofx.Equalizer

/**
 * Process-wide owner of the system Equalizer for the player's audio session.
 *
 * The effect used to be created and released by each screen, so every band went back to flat
 * as soon as the user left the screen. Now the playback service attaches the effect when it
 * starts, the UI only reads and changes it, and band levels are stored in SharedPreferences.
 */
object LunaEqualizer {
    private const val PREFS = "luna_eq"
    private var equalizer: Equalizer? = null
    private var sessionId = 0

    @Synchronized
    fun obtain(context: Context, audioSessionId: Int): Equalizer? {
        if (audioSessionId <= 0) return null
        if (equalizer != null && sessionId == audioSessionId) return equalizer
        releaseLocked()
        equalizer = runCatching { Equalizer(0, audioSessionId).apply { enabled = true } }.getOrNull()
        sessionId = audioSessionId
        equalizer?.let { restore(context.applicationContext, it) }
        return equalizer
    }

    @Synchronized
    fun setBand(context: Context, band: Int, levelMillibel: Short) {
        val eq = equalizer ?: return
        runCatching {
            eq.setBandLevel(band.toShort(), levelMillibel)
            prefs(context).edit().putInt("band_$band", levelMillibel.toInt()).apply()
        }
    }

    @Synchronized
    fun reset(context: Context) {
        val eq = equalizer ?: return
        runCatching {
            for (band in 0 until eq.numberOfBands) eq.setBandLevel(band.toShort(), 0)
        }
        prefs(context).edit().clear().apply()
    }

    @Synchronized
    fun release() = releaseLocked()

    private fun releaseLocked() {
        runCatching { equalizer?.release() }
        equalizer = null
        sessionId = 0
    }

    private fun restore(context: Context, eq: Equalizer) {
        val saved = prefs(context)
        val range = eq.bandLevelRange
        for (band in 0 until eq.numberOfBands) {
            if (!saved.contains("band_$band")) continue
            val level = saved.getInt("band_$band", 0).coerceIn(range[0].toInt(), range[1].toInt())
            runCatching { eq.setBandLevel(band.toShort(), level.toShort()) }
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
