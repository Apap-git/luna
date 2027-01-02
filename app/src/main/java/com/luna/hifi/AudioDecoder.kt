package com.luna.hifi

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/** Первые [seconds] секунд трека в моно 16 бит. Возвращает (сэмплы, частота). */
internal fun decodeMono(context: Context, uri: Uri, seconds: Int = 120): Pair<ShortArray, Int>? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
        } ?: return null
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var isFloat = false
        val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME).orEmpty())
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()
        val info = MediaCodec.BufferInfo()
        var mono: ShortArray? = null
        var size = 0
        var inputDone = false
        var idle = 0
        while (idle < 500) {
            if (!inputDone) {
                val i = decoder.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val n = extractor.readSampleData(decoder.getInputBuffer(i) ?: return null, 0)
                    if (n < 0) {
                        decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val o = decoder.dequeueOutputBuffer(info, 10_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val out = decoder.outputFormat
                rate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                isFloat = out.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    out.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            } else if (o >= 0) {
                idle = 0
                val data = mono ?: ShortArray(rate * seconds).also { mono = it }
                val buffer = decoder.getOutputBuffer(o) ?: return null
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                val bytes = buffer.slice().order(ByteOrder.nativeOrder())
                val frames = info.size / (channels * if (isFloat) 4 else 2)
                var f = 0
                while (f < frames && size < data.size) {
                    var total = 0f
                    for (c in 0 until channels) {
                        total += if (isFloat) bytes.getFloat((f * channels + c) * 4) * 32767f
                        else bytes.getShort((f * channels + c) * 2).toFloat()
                    }
                    data[size++] = (total / channels).toInt().coerceIn(-32768, 32767).toShort()
                    f++
                }
                decoder.releaseOutputBuffer(o, false)
                if (size >= data.size || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            } else {
                idle++
            }
        }
        return mono?.let { it.copyOf(size) to rate }
    } finally {
        runCatching { codec?.stop() }
        codec?.release()
        extractor.release()
    }
}
