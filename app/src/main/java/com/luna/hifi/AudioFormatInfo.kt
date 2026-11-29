package com.luna.hifi

import android.content.Context
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener
import org.json.JSONObject

/** The decoder input format, not a claim about DAC output or bit-perfect delivery. */
data class AudioFormatInfo(
    val mimeType: String = "—",
    val codecs: String = "—",
    val sampleRateHz: Int = Format.NO_VALUE,
    val channelCount: Int = Format.NO_VALUE,
    val bitrate: Int = Format.NO_VALUE
) {
    val sampleRateLabel: String
        get() = if (sampleRateHz > 0) "${"%.1f".format(sampleRateHz / 1000.0)} kHz" else "Не сообщается"

    val channelsLabel: String
        get() = when (channelCount) {
            1 -> "Mono"
            2 -> "Stereo"
            in 3..Int.MAX_VALUE -> "$channelCount каналов"
            else -> "Не сообщается"
        }

    val bitrateLabel: String
        get() = if (bitrate > 0) "${bitrate / 1000} kbps" else "Не сообщается / VBR"

    companion object {
        private const val PREFS = "luna_audio_format"
        private const val KEY = "current"

        fun load(context: Context): AudioFormatInfo {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
                ?: return AudioFormatInfo()
            return runCatching {
                val json = JSONObject(raw)
                AudioFormatInfo(
                    mimeType = json.optString("mime", "—"),
                    codecs = json.optString("codecs", "—"),
                    sampleRateHz = json.optInt("sampleRate", Format.NO_VALUE),
                    channelCount = json.optInt("channels", Format.NO_VALUE),
                    bitrate = json.optInt("bitrate", Format.NO_VALUE)
                )
            }.getOrDefault(AudioFormatInfo())
        }

        @OptIn(UnstableApi::class)
        fun save(context: Context, format: Format) {
            val info = AudioFormatInfo(
                mimeType = format.sampleMimeType ?: "—",
                codecs = format.codecs ?: "—",
                sampleRateHz = format.sampleRate,
                channelCount = format.channelCount,
                bitrate = format.bitrate
            )
            val json = JSONObject()
                .put("mime", info.mimeType)
                .put("codecs", info.codecs)
                .put("sampleRate", info.sampleRateHz)
                .put("channels", info.channelCount)
                .put("bitrate", info.bitrate)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json.toString()).apply()
        }

        fun clear(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        }
    }
}

@OptIn(UnstableApi::class)
class LunaAudioAnalyticsListener(private val context: Context) : AnalyticsListener {
    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
    ) {
        AudioFormatInfo.save(context, format)
    }

    override fun onAudioDisabled(
        eventTime: AnalyticsListener.EventTime,
        decoderCounters: androidx.media3.exoplayer.DecoderCounters
    ) {
        AudioFormatInfo.clear(context)
    }
}
