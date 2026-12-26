package com.luna.hifi

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

/**
 * Волнистый сик-бар в духе Material 3 Expressive.
 *
 * Пройденная часть дорожки это бегущая волна, непройденная ровная линия, а ползунок вертикальная «таблетка».
 * Пока трек играет, волна плывёт; на паузе и при перетаскивании она плавно выпрямляется (пружиной), а ползунок
 * при касании становится тоньше. Позиция двигается по кадрам (rememberSmoothPosition), поэтому ползунок
 * идёт плавно, а не шагами раз в 450 мс.
 *
 * Свой рисунок на Canvas вместо Slider: в стабильном Material 3 волнистого ползунка нет, а экспериментальные
 * Expressive-компоненты привязаны к версии библиотеки, и новее ставить нельзя.
 *
 * @param positionMs позиция, которую сообщает плеер.
 * @param onDrag вызывается при каждом касании или движении пальцем (позиция в мс): для подписи времени.
 * @param onSeek вызывается, когда палец отпущен или был тап: тут надо перемотать трек.
 */
@Composable
fun WavySeekBar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onDrag: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = LunaAccent,
    inactiveColor: Color = Color(0xFF263040)
) {
    val currentDuration by rememberUpdatedState(durationMs.coerceAtLeast(1L))
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnSeek by rememberUpdatedState(onSeek)

    // Плавная позиция по кадрам. Её же перезаписываем при перемотке, чтобы ползунок не отскакивал назад,
    // пока плеер не сообщит новую позицию.
    val smooth = rememberSmoothPosition(positionMs, isPlaying)

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    // Волна «дышит»: есть, пока играет и не тянем, иначе плавно становится прямой.
    val amplitude by animateFloatAsState(
        targetValue = if (isPlaying && !dragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "seekAmplitude"
    )
    // При касании ползунок худеет, как в M3 Expressive.
    val thumbWidthDp by animateFloatAsState(
        targetValue = if (dragging) 3f else 5f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "seekThumbWidth"
    )

    // Фаза волны течёт, пока играет трек.
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            var last = withFrameNanos { it }
            while (isActive) {
                val now = withFrameNanos { it }
                phase += (now - last) / 1_000_000_000f * WAVE_SPEED
                last = now
            }
        }
    }

    val path = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .semantics { contentDescription = "Перемотка трека" }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = fractionAt(offset.x, size.width.toFloat(), TRACK_PADDING.toPx())
                    val target = (fraction * currentDuration).toLong()
                    smooth.longValue = target
                    currentOnDrag(target)
                    currentOnSeek(target)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragFraction = fractionAt(offset.x, size.width.toFloat(), TRACK_PADDING.toPx())
                        currentOnDrag((dragFraction * currentDuration).toLong())
                    },
                    onDragEnd = {
                        val target = (dragFraction * currentDuration).toLong()
                        smooth.longValue = target
                        dragging = false
                        currentOnSeek(target)
                    },
                    // Отмена жеста считается отпусканием пальца, как у обычного Slider: так экран не зависнет в режиме перетаскивания.
                    onDragCancel = {
                        val target = (dragFraction * currentDuration).toLong()
                        smooth.longValue = target
                        dragging = false
                        currentOnSeek(target)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = fractionAt(change.position.x, size.width.toFloat(), TRACK_PADDING.toPx())
                        currentOnDrag((dragFraction * currentDuration).toLong())
                    }
                )
            }
    ) {
        val pad = TRACK_PADDING.toPx()
        val left = pad
        val right = size.width - pad
        val centerY = size.height / 2f
        val strokeWidth = 4.dp.toPx()

        val fraction = if (dragging) {
            dragFraction
        } else {
            (smooth.longValue.toFloat() / currentDuration).coerceIn(0f, 1f)
        }
        val thumbX = left + (right - left) * fraction

        // Просвет между волной/линией и ползунком.
        val gap = 6.dp.toPx()
        val waveEnd = (thumbX - gap).coerceAtLeast(left)

        // Пройденная часть: волна.
        if (waveEnd > left + 0.5f) {
            val amp = WAVE_AMPLITUDE.toPx() * amplitude
            val wavelength = WAVE_LENGTH.toPx()
            val taper = 10.dp.toPx()
            val step = 1.dp.toPx()
            path.rewind()
            var x = left
            var first = true
            while (true) {
                // К обоим концам волна плавно сходит на нет, чтобы начало и стык с ползунком были ровными.
                val edge = minOf((x - left) / taper, (waveEnd - x) / taper).coerceIn(0f, 1f)
                val y = centerY + amp * edge * sin(2f * PI.toFloat() * (x - left) / wavelength - phase)
                if (first) {
                    path.moveTo(x, y)
                    first = false
                } else {
                    path.lineTo(x, y)
                }
                if (x >= waveEnd) break
                x = minOf(x + step, waveEnd)
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Непройденная часть: прямая линия.
        val restStart = thumbX + gap
        if (restStart < right) {
            drawLine(
                color = inactiveColor,
                start = Offset(restStart, centerY),
                end = Offset(right, centerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }

        // Ползунок: вертикальная таблетка.
        val thumbWidth = thumbWidthDp.dp.toPx()
        val thumbHeight = 22.dp.toPx()
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(thumbX - thumbWidth / 2f, centerY - thumbHeight / 2f),
            size = Size(thumbWidth, thumbHeight),
            cornerRadius = CornerRadius(thumbWidth / 2f)
        )
    }
}

// Скорость бега волны, радиан в секунду (один оборот примерно за 2,3 секунды).
private const val WAVE_SPEED = 2.7f
private val WAVE_AMPLITUDE = 3.dp
private val WAVE_LENGTH = 24.dp
// Отступ дорожки от краёв, чтобы ползунок в крайних положениях не упирался в край экрана.
private val TRACK_PADDING = 8.dp

/** Доля пути 0..1, соответствующая горизонтальной координате касания. */
private fun fractionAt(x: Float, width: Float, padding: Float): Float {
    val track = width - 2f * padding
    return if (track <= 0f) 0f else ((x - padding) / track).coerceIn(0f, 1f)
}
