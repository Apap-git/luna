package com.luna.hifi

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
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
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Сколько точек в облаке спектра. Это главная ручка нагрузки: если телефон начнёт задыхаться,
 * уменьши (например до 1200 или 800); хватает запаса, можно поднять до 2500.
 */
const val SPECTRUM_DOT_COUNT = 1800

/** Цвет точек. Белый, как у облака в референсе; можно поставить LunaAccent, чтобы точки были лаймовыми. */
private val SpectrumDotColor = Color(0xFFF4F6F8)

private const val ALPHA_LEVELS = 4
private const val SIZE_CLASSES = 2
private const val LAYERS = 3

/** Во сколько раз каждая из трёх «лент» ниже самой высокой: так облако получается объёмным, а не плоской линией. */
private val LayerScale = floatArrayOf(1f, 0.72f, 0.46f)

/** Постоянные случайные свойства точек. Считаются один раз, а не на каждый кадр. */
private class DotField(count: Int) {
    /** Положение вдоль ширины, 0..1. Золотое сечение ровно рассыпает точки без сортировки и кучек. */
    val x = FloatArray(count) { ((it * 0.61803398875f) % 1f) }
    /** Случайный сдвиг по вертикали внутри ленты, 0..1. */
    val v = FloatArray(count)
    val phase = FloatArray(count)
    /** 0 = мелкая точка, 1 = крупная. */
    val sizeClass = IntArray(count)

    init {
        val random = Random(7)
        for (i in 0 until count) {
            v[i] = random.nextFloat()
            phase[i] = random.nextFloat() * (2f * PI.toFloat())
            sizeClass[i] = if (random.nextFloat() > 0.78f) 1 else 0
        }
    }
}

/**
 * Облако точек вместо столбиков спектра. Точки лежат тремя волнистыми лентами; высота ленты в каждой точке
 * по ширине следует за уровнем звука на этой частоте (слева басы, справа верха), поэтому волна «дышит» под музыку.
 * Точки ярче в центре ленты и разреженнее к краям, плюс лёгкое постоянное колыхание, чтобы облако жило и в паузах.
 *
 * [levels] отдаёт текущие уровни полос 0..1. Лямбда читается только при рисовании: так облако обновляется
 * каждый кадр, а экран не перекомпонуется.
 *
 * Для скорости точки не рисуются по одной: они раскладываются по 8 корзинам (4 яркости * 2 размера) в заранее
 * выделенные массивы, и каждая корзина уходит на экран одним вызовом drawPoints.
 */
@Composable
fun SpectrumDots(levels: () -> List<Float>, modifier: Modifier = Modifier) {
    val dots = remember { DotField(SPECTRUM_DOT_COUNT) }
    // Постоянное медленное время для колыхания. Читается в draw, поэтому тоже не вызывает перекомпоновку.
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            timeSec += (now - last) / 1_000_000_000f
            last = now
        }
    }

    val buckets = remember { Array(ALPHA_LEVELS * SIZE_CLASSES) { FloatArray(SPECTRUM_DOT_COUNT * 2) } }
    val counts = remember { IntArray(ALPHA_LEVELS * SIZE_CLASSES) }
    val paint = remember {
        Paint().apply {
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
    }

    Canvas(modifier = modifier) {
        val bands = levels()
        if (bands.isEmpty()) return@Canvas
        counts.fill(0)

        val width = size.width
        val height = size.height
        val baseline = height * 0.84f
        val maxRise = height * 0.70f
        val smallDot = 1.3.dp.toPx()
        val bigDot = 2.3.dp.toPx()
        val idleAmplitude = 2.5.dp.toPx()
        val time = timeSec

        for (i in 0 until SPECTRUM_DOT_COUNT) {
            val xf = dots.x[i]
            val level = sampleBands(bands, xf)

            val layer = i % LAYERS
            val rise = level * maxRise * LayerScale[layer]
            // Лента толще там, где громче: облако расходится на пиках.
            val thickness = 6.dp.toPx() + rise * 0.30f
            val centered = dots.v[i] * 2f - 1f            // -1..1 поперёк ленты
            val scatter = centered * thickness * 0.5f
            val idle = sin(time * 1.4f + xf * 9f + dots.phase[i]) * idleAmplitude * (0.4f + layer * 0.3f)

            val px = xf * width + sin(time * 0.8f + dots.phase[i]) * 1.2f
            val py = baseline - rise + scatter + idle

            // Яркость: центр ленты ярче краёв, плюс чуть ярче там, где громче.
            val closeToCenter = 1f - abs(centered)
            val brightness = (closeToCenter * closeToCenter * 0.75f + level * 0.25f).coerceIn(0f, 1f)
            val alphaLevel = (brightness * ALPHA_LEVELS).toInt().coerceIn(0, ALPHA_LEVELS - 1)
            val bucket = alphaLevel * SIZE_CLASSES + dots.sizeClass[i]

            val n = counts[bucket]
            buckets[bucket][n * 2] = px
            buckets[bucket][n * 2 + 1] = py
            counts[bucket] = n + 1
        }

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            for (alphaLevel in 0 until ALPHA_LEVELS) {
                val alpha = 0.18f + 0.82f * (alphaLevel + 1) / ALPHA_LEVELS
                paint.color = SpectrumDotColor.copy(alpha = alpha).toArgb()
                for (sizeClass in 0 until SIZE_CLASSES) {
                    val bucket = alphaLevel * SIZE_CLASSES + sizeClass
                    val n = counts[bucket]
                    if (n == 0) continue
                    paint.strokeWidth = if (sizeClass == 0) smallDot else bigDot
                    native.drawPoints(buckets[bucket], 0, n * 2, paint)
                }
            }
        }
    }
}

/**
 * Уровень в точке xf (0..1 по ширине) между центрами полос. Линейная интерполяция с «сглаженным» переходом,
 * чтобы гребень волны был плавным, а не ломаным по 32 столбикам.
 */
private fun sampleBands(bands: List<Float>, xf: Float): Float {
    val n = bands.size
    val p = xf * n - 0.5f
    val i0 = floor(p).toInt().coerceIn(0, n - 1)
    val i1 = (i0 + 1).coerceAtMost(n - 1)
    val t = (p - i0).coerceIn(0f, 1f)
    val smooth = t * t * (3f - 2f * t)
    return (bands[i0] * (1f - smooth) + bands[i1] * smooth).coerceIn(0f, 1f)
}
