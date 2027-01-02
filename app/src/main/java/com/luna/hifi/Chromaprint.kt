package com.luna.hifi

import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlin.math.*

/** Порт Chromaprint 1.5.1 (алгоритм 2, как у fpcalc) на Kotlin. Без Android. */
object Chromaprint {
    const val RATE = 11025
    private const val FRAME = 4096
    private const val HOP = 1365

    // тип, y, высота, ширина, три порога
    private val CLASSIFIERS = ("0 4 3 15 1.98215 2.35817 2.63523;4 4 6 15 -1.03809 -0.651211 -0.282167;1 0 4 16 -0.298702 0.119262 0.558497;" +
        "3 8 2 12 -0.105439 0.0153946 0.135898;3 4 4 8 -0.142891 0.0258736 0.200632;4 0 3 5 -0.826319 -0.590612 -0.368214;" +
        "1 2 2 9 -0.557409 -0.233035 0.0534525;2 7 3 4 -0.0646826 0.00620476 0.0784847;2 6 2 16 -0.192387 -0.029699 0.215855;" +
        "2 1 3 2 -0.0397818 -0.00568076 0.0292026;5 10 1 15 -0.53823 -0.369934 -0.190235;3 6 2 10 -0.124877 0.0296483 0.139239;" +
        "2 1 1 14 -0.101475 0.0225617 0.231971;3 5 6 4 -0.0799915 -0.00729616 0.063262;1 9 2 12 -0.272556 0.019424 0.302559;" +
        "3 4 2 14 -0.164292 -0.0321188 0.0846339").split(";").map { line -> line.split(" ").map { it.toDouble() }.toDoubleArray() }

    /** Сырой отпечаток из моно 11025 Гц. */
    fun raw(pcm: ShortArray): IntArray {
        val window = DoubleArray(FRAME) { (0.54 - 0.46 * cos(it * 2 * PI / (FRAME - 1))) / 32767 }
        val first = (FRAME * 28.0 / RATE).roundToInt()
        val last = (FRAME * 3520.0 / RATE).roundToInt()
        val note = IntArray(last) {
            if (it < first) 0 else {
                val octave = log2(it * RATE.toDouble() / FRAME / 27.5)
                (12 * (octave - floor(octave))).toInt()
            }
        }
        val chroma = ArrayList<DoubleArray>()
        val re = DoubleArray(FRAME)
        val im = DoubleArray(FRAME)
        var start = 0
        while (start + FRAME <= pcm.size) {
            for (i in 0 until FRAME) { re[i] = pcm[start + i] * window[i]; im[i] = 0.0 }
            fft(re, im)
            val bands = DoubleArray(12)
            for (i in first until last) bands[note[i]] += re[i] * re[i] + im[i] * im[i]
            chroma.add(bands)
            start += HOP
        }
        val rows = chroma.size - 4
        if (rows < 16) return IntArray(0)
        // Сглаживание по времени, нормировка и интегральное изображение.
        val weights = doubleArrayOf(0.25, 0.75, 1.0, 0.75, 0.25)
        val sum = Array(rows + 1) { DoubleArray(13) }
        for (t in 0 until rows) {
            val v = DoubleArray(12)
            for (j in 0 until 5) for (b in 0 until 12) v[b] += chroma[t + j][b] * weights[j]
            var squares = 0.0
            for (value in v) squares += value * value
            val norm = sqrt(squares)
            var line = 0.0
            for (b in 0 until 12) {
                if (norm >= 0.01) line += v[b] / norm
                sum[t + 1][b + 1] = sum[t][b + 1] + line
            }
        }
        fun area(x1: Int, y1: Int, x2: Int, y2: Int) = sum[x2][y2] - sum[x1][y2] - sum[x2][y1] + sum[x1][y1]
        val gray = intArrayOf(0, 1, 3, 2)
        return IntArray(rows - 15) { x ->
            var bits = 0
            for (c in CLASSIFIERS) {
                val y = c[1].toInt()
                val h = c[2].toInt()
                val w = c[3].toInt()
                val end = x + w
                val top = y + h
                val xm = x + w / 2
                val ym = y + h / 2
                val h3 = h / 3
                val w3 = w / 3
                var a = 0.0
                var b = 0.0
                when (c[0].toInt()) {
                    0 -> a = area(x, y, end, top)
                    1 -> { a = area(x, ym, end, top); b = area(x, y, end, ym) }
                    2 -> { a = area(xm, y, end, top); b = area(x, y, xm, top) }
                    3 -> { a = area(x, ym, xm, top) + area(xm, y, end, ym); b = area(x, y, xm, ym) + area(xm, ym, end, top) }
                    4 -> { a = area(x, y + h3, end, y + 2 * h3); b = area(x, y, end, y + h3) + area(x, y + 2 * h3, end, top) }
                    5 -> { a = area(x + w3, y, x + 2 * w3, top); b = area(x, y, x + w3, top) + area(x + 2 * w3, y, end, top) }
                }
                val value = ln((1 + a) / (1 + b))
                val q = if (value < c[5]) (if (value < c[4]) 0 else 1) else (if (value < c[6]) 2 else 3)
                bits = (bits shl 2) or gray[q]
            }
            bits
        }
    }

    /** Сжатый вид, который принимает AcoustID. */
    fun compress(print: IntArray): String {
        val normal = ArrayList<Int>()
        val extra = ArrayList<Int>()
        var previous = 0
        for (value in print) {
            var x = value xor previous
            previous = value
            var bit = 1
            var lastBit = 0
            while (x != 0) {
                if (x and 1 != 0) {
                    val d = bit - lastBit
                    normal.add(min(d, 7))
                    if (d >= 7) extra.add(d - 7)
                    lastBit = bit
                }
                x = x ushr 1
                bit++
            }
            normal.add(0)
        }
        val out = ByteArrayOutputStream()
        out.write(1); out.write(print.size shr 16); out.write(print.size shr 8); out.write(print.size)
        fun pack(values: List<Int>, width: Int) {
            var acc = 0
            var n = 0
            for (v in values) {
                acc = acc or (v shl n)
                n += width
                while (n >= 8) { out.write(acc); acc = acc ushr 8; n -= 8 }
            }
            if (n > 0) out.write(acc)
        }
        pack(normal, 3)
        pack(extra, 5)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    /** Моно любой частоты в 11025 Гц (sinc с окном Ханна). */
    fun resample(input: ShortArray, rate: Int): ShortArray {
        if (rate == RATE) return input
        val step = rate.toDouble() / RATE
        val cut = min(1.0, 0.92 / step)
        val half = ceil(16 / cut).toInt()
        return ShortArray((input.size / step).toInt()) { n ->
            val center = n * step
            var acc = 0.0
            var weight = 0.0
            for (i in max(0, center.toInt() - half)..min(input.lastIndex, center.toInt() + half)) {
                val d = i - center
                if (abs(d) > half) continue
                val x = PI * d * cut
                val k = (if (x == 0.0) 1.0 else sin(x) / x) * (0.5 + 0.5 * cos(PI * d / half))
                acc += input[i] * k
                weight += k
            }
            (acc / weight).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val wr = cos(-2 * PI / len)
            val wi = sin(-2 * PI / len)
            for (s in 0 until n step len) {
                var cr = 1.0
                var ci = 0.0
                for (k in 0 until len / 2) {
                    val p = s + k
                    val q = p + len / 2
                    val tr = re[q] * cr - im[q] * ci
                    val ti = re[q] * ci + im[q] * cr
                    re[q] = re[p] - tr; im[q] = im[p] - ti
                    re[p] += tr; im[p] += ti
                    val next = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = next
                }
            }
            len = len shl 1
        }
    }
}
