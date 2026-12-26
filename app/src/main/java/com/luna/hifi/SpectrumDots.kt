package com.luna.hifi

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Число точек в облаке: главная ручка нагрузки. */
const val SPECTRUM_DOT_COUNT = 6900

private val SpectrumDotColor = Color(0xFFF4F6F8)

/** Сила разлёта при реакции на звук. */
private const val PUSH = 0.86f

private val Alphas = floatArrayOf(0.3f, 0.55f, 0.85f, 1f)
private val DotSizes = floatArrayOf(0.9f, 1.1f, 1.35f, 2.18f)

/** Постоянные свойства точек на шаре: считаются один раз. */
private class CloudPoints(count: Int) {
    val x = FloatArray(count)
    val y = FloatArray(count)
    val z = FloatArray(count)
    val r = FloatArray(count)
    val phase = FloatArray(count)
    val speed = FloatArray(count)
    val k = FloatArray(count)

    init {
        val random = Random(7)
        for (i in 0 until count) {
            val u = random.nextFloat() * 2f - 1f
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val s = sqrt(1f - u * u)
            x[i] = s * cos(angle)
            y[i] = u
            z[i] = s * sin(angle)
            r[i] = random.nextFloat().pow(0.45f)
            phase[i] = random.nextFloat() * 2f * PI.toFloat()
            speed[i] = 0.5f + random.nextFloat() * 1.8f
            k[i] = random.nextFloat()
        }
    }
}

/** Движение облака: удар баса, закрутка от середины, искры от верхов, взрыв после тишины. */
private class CloudMotion {
    var time = 0f
    var rotation = 0f
    var twist = 0f
    var shock = 0f
    var burst = 0f
    var mid = 0f
    var high = 0f
    var loud = 0f
    var lastKick = -9f
    private var shockSpeed = 0f
    private var bassAverage = 0f
    private var quiet = 0f

    fun step(bands: List<Float>, dt: Float) {
        if (bands.isEmpty()) return
        time += dt
        val bass = average(bands, 0f, 0.16f)
        mid = average(bands, 0.25f, 0.65f)
        high = average(bands, 0.72f, 1f)
        loud = (average(bands, 0f, 1f) * 1.6f).coerceAtMost(1f)
        if (bass > 0.35f && bass - bassAverage > 0.08f && time - lastKick > 0.2f) {
            lastKick = time
            shockSpeed += (1.6f + bass * 2f) * PUSH
            if (quiet > 0.7f) burst = 1f
            quiet = 0f
        }
        bassAverage += (bass - bassAverage) * (dt * 7f).coerceAtMost(1f)
        if (loud < 0.15f) quiet += dt else if (loud > 0.3f && time - lastKick > 0.4f) quiet = 0f
        shockSpeed += (-140f * shock - 11f * shockSpeed) * dt
        shock += shockSpeed * dt
        burst *= exp(-dt * 2.4f)
        rotation += dt * (0.1f + mid * 1.3f * PUSH)
        twist += dt * mid * 1.4f * PUSH
    }

    private fun average(bands: List<Float>, from: Float, to: Float): Float {
        val start = (bands.size * from).toInt()
        val end = (bands.size * to).toInt().coerceIn(start + 1, bands.size)
        var sum = 0f
        for (i in start until end) sum += bands[i]
        return sum / (end - start)
    }
}

/**
 * Бесформенное облако точек. Canvas не обрезает рисунок, поэтому на ударах точки улетают за края.
 * Точки уходят на экран четырьмя вызовами drawPoints из заранее выделенных массивов.
 */
@Composable
fun SpectrumDots(levels: () -> List<Float>, modifier: Modifier = Modifier) {
    val points = remember { CloudPoints(SPECTRUM_DOT_COUNT) }
    val motion = remember { CloudMotion() }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            motion.step(levels(), ((now - last) / 1_000_000_000f).coerceIn(0f, 0.033f))
            last = now
            frame = now
        }
    }
    val buckets = remember { Array(Alphas.size) { FloatArray(SPECTRUM_DOT_COUNT * 2) } }
    val counts = remember { IntArray(Alphas.size) }
    val random = remember { Random(11) }
    val paint = remember {
        Paint().apply {
            isAntiAlias = true
            strokeCap = Paint.Cap.SQUARE
            style = Paint.Style.STROKE
        }
    }

    Canvas(modifier = modifier) {
        if (frame == 0L) return@Canvas
        counts.fill(0)
        val dp = 1.dp.toPx()
        val base = minOf(size.width, 340f * dp) * 0.27f * (0.62f + motion.loud * 0.5f)
        val radiusX = base * 1.56f
        val radiusY = base * 1.93f
        val t = motion.time
        val age = t - motion.lastKick
        val front = age * 3.4f
        val wave = (1f - age * 2.4f).coerceAtLeast(0f) * 0.45f * PUSH
        val turbulence = 0.07f + motion.mid * 0.3f * PUSH

        for (i in 0 until SPECTRUM_DOT_COUNT) {
            val px = points.x[i]
            val py = points.y[i]
            val pz = points.z[i]
            val pr = points.r[i]
            val angle = motion.rotation + motion.twist * (1f - pr)
            val c = cos(angle)
            val s = sin(angle)
            val x = px * c - pz * s
            val z = px * s + pz * c
            val lump = 1f + 0.2f * sin(px * 3f + t * 0.7f) * sin(py * 2.5f - t * 0.5f) +
                0.15f * sin(pz * 4f + py * 2f + t * 0.9f)
            val d = (pr - front) / 0.14f
            val radius = pr * lump * (1f + motion.shock + wave * exp(-d * d)) +
                motion.burst * points.k[i] * 1.2f * PUSH
            var sx = size.width / 2f +
                (x * radius + sin(t * points.speed[i] + points.phase[i] + py * 4f) * turbulence) * radiusX
            var sy = size.height / 2f +
                (py * radius + cos(t * points.speed[i] * 1.3f + points.phase[i] * 2f + x * 4f) * turbulence) * radiusY
            var bucket = if (z < -0.35f) 0 else if (z < 0.35f) 1 else 2
            if (pr > 0.72f && random.nextFloat() < motion.high * 0.14f) {
                bucket = 3
                sx += (random.nextFloat() - 0.5f) * 24f * PUSH * dp
                sy += (random.nextFloat() - 0.5f) * 24f * PUSH * dp
            }
            val n = counts[bucket]
            buckets[bucket][n * 2] = sx
            buckets[bucket][n * 2 + 1] = sy
            counts[bucket] = n + 1
        }

        drawIntoCanvas { canvas ->
            for (b in Alphas.indices) {
                paint.color = SpectrumDotColor.copy(alpha = Alphas[b]).toArgb()
                paint.strokeWidth = DotSizes[b] * dp
                canvas.nativeCanvas.drawPoints(buckets[b], 0, counts[b] * 2, paint)
            }
        }
    }
}
