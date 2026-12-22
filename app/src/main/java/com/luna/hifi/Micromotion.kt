package com.luna.hifi

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Пружинное «вдавливание»: при касании элемент чуть сжимается, после отпускания пружинит обратно.
 * Даже очень быстрый тап даёт заметный отклик: сжатие успевает доиграть, и только потом идёт возврат.
 *
 * Ставь модификатор ПЕРВЫМ в цепочке, тогда сжимается всё, включая фон и форму.
 */
@Composable
fun Modifier.pressScale(interactionSource: InteractionSource, pressedScale: Float = 0.9f): Modifier {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> scale.animateTo(pressedScale, tween(durationMillis = 80))
                // Возврат запускаем отдельно, чтобы новое нажатие могло его прервать.
                is PressInteraction.Release, is PressInteraction.Cancel -> launch {
                    scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow))
                }
                else -> Unit
            }
        }
    }
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** IconButton, который пружинит при нажатии. [modifier] задаёт размер и фон, они сжимаются вместе с содержимым. */
@Composable
fun SpringIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        modifier = Modifier.pressScale(source, 0.85f).then(modifier),
        interactionSource = source,
        content = content
    )
}

// Вершины двух четырёхугольников, из которых собирается значок: x1,y1, x2,y2, x3,y3, x4,y4 в долях размера.
// «Играть»: левый трапеция + правый «носик» вместе дают треугольник.
private val PlayLeft = floatArrayOf(0.20f, 0.10f, 0.50f, 0.28f, 0.50f, 0.72f, 0.20f, 0.90f)
private val PlayRight = floatArrayOf(0.50f, 0.28f, 0.88f, 0.50f, 0.88f, 0.50f, 0.50f, 0.72f)
// «Пауза»: две вертикальные планки.
private val PauseLeft = floatArrayOf(0.14f, 0.12f, 0.38f, 0.12f, 0.38f, 0.88f, 0.14f, 0.88f)
private val PauseRight = floatArrayOf(0.62f, 0.12f, 0.86f, 0.12f, 0.86f, 0.88f, 0.62f, 0.88f)

/**
 * Значок play/pause, который перетекает из треугольника в две планки и обратно (пружиной), а не меняется щелчком.
 * [isPlaying] = true показывает «паузу», false показывает «играть».
 */
@Composable
fun PlayPauseMorph(isPlaying: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
        label = "playPauseMorph"
    )
    val path = remember { Path() }
    Canvas(modifier = modifier.semantics { contentDescription = if (isPlaying) "Пауза" else "Играть" }) {
        val width = size.width
        val height = size.height
        val t = progress

        fun addQuad(from: FloatArray, to: FloatArray) {
            for (i in 0 until 4) {
                val x = (from[i * 2] + (to[i * 2] - from[i * 2]) * t) * width
                val y = (from[i * 2 + 1] + (to[i * 2 + 1] - from[i * 2 + 1]) * t) * height
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }

        path.rewind()
        addQuad(PlayLeft, PauseLeft)
        addQuad(PlayRight, PauseRight)
        drawPath(path, tint)
        // Обводка со скруглёнными стыками смягчает острые углы.
        drawPath(path, tint, style = Stroke(width = width * 0.07f, join = StrokeJoin.Round))
    }
}

private const val CASCADE_ITEMS = 12
private val CascadeEase = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Каскадное появление списка библиотеки показываем один раз за запуск приложения, чтобы не мельтешило при каждом возврате. */
object LibraryCascade {
    var done = false
}

/** Первые строки списка выезжают снизу и проявляются по очереди. */
@Composable
fun Modifier.cascadeIn(index: Int): Modifier {
    val animate = remember { !LibraryCascade.done && index < CASCADE_ITEMS }
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animate) {
            progress.animateTo(
                1f,
                tween(durationMillis = 450, delayMillis = index * 45, easing = CascadeEase)
            )
        }
    }
    if (index == 0) {
        LaunchedEffect(Unit) {
            delay(1200)
            LibraryCascade.done = true
        }
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 28.dp.toPx()
    }
}
