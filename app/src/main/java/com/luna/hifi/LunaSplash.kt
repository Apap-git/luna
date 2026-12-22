package com.luna.hifi

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashBackground: Color get() = LunaPalette.background
private val SplashText = Color(0xFFF4F6F8)
private val SplashEase = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Три столбика знака: левый, правый, верх и низ в координатах иконки приложения (ic_launcher_foreground, 108x108). */
private val SplashBars = listOf(
    floatArrayOf(48f, 56f, 48f, 61f),
    floatArrayOf(61f, 69f, 36f, 72f),
    floatArrayOf(74f, 82f, 27f, 83f)
)

/**
 * Заставка при запуске: знак LUNA (тот же, что на иконке) собирается на глазах, столбики эквалайзера
 * вырастают по очереди с пружинкой, название раскрывается из разреженного, потом всё плавно растворяется
 * и открывает приложение. Тап по экрану пропускает заставку.
 */
@Composable
fun LunaSplash(onFinished: () -> Unit) {
    val markAlpha = remember { Animatable(0f) }
    val markScale = remember { Animatable(0.7f) }
    val bars = remember { List(SplashBars.size) { Animatable(0f) } }
    val title = remember { Animatable(0f) }
    val subtitle = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }
    val currentOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(skipped) {
        if (!skipped) {
            coroutineScope {
                launch { markAlpha.animateTo(1f, tween(durationMillis = 350)) }
                launch { markScale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)) }
                bars.forEachIndexed { i, bar ->
                    launch {
                        delay(220L + i * 130L)
                        bar.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
                    }
                }
                launch { title.animateTo(1f, tween(durationMillis = 700, delayMillis = 420, easing = SplashEase)) }
                launch { subtitle.animateTo(1f, tween(durationMillis = 450, delayMillis = 850)) }
            }
            delay(350)
        }
        exit.animateTo(1f, tween(durationMillis = if (skipped) 220 else 420))
        currentOnFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f - exit.value
                val grow = 1f + exit.value * 0.08f
                scaleX = grow
                scaleY = grow
            }
            .background(SplashBackground)
            .pointerInput(Unit) { detectTapGestures { skipped = true } },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Canvas(
                modifier = Modifier
                    .size(128.dp)
                    .graphicsLayer {
                        alpha = markAlpha.value
                        scaleX = markScale.value
                        scaleY = markScale.value
                    }
            ) {
                // Знак занимает в иконке x 28..82 и y 25..83: вписываем этот прямоугольник в холст по центру.
                val unit = size.minDimension / 58f
                val originX = (size.width - 54f * unit) / 2f - 28f * unit
                val originY = (size.height - 58f * unit) / 2f - 25f * unit
                fun x(value: Float) = originX + value * unit
                fun y(value: Float) = originY + value * unit

                // Буква L.
                val letter = Path()
                letter.moveTo(x(28f), y(25f))
                letter.lineTo(x(38f), y(25f))
                letter.lineTo(x(38f), y(73f))
                letter.lineTo(x(67f), y(73f))
                letter.lineTo(x(67f), y(83f))
                letter.lineTo(x(28f), y(83f))
                letter.close()
                drawPath(letter, LunaAccent)

                // Столбики растут снизу вверх.
                SplashBars.forEachIndexed { i, bar ->
                    val left = bar[0]
                    val right = bar[1]
                    val top = bar[2]
                    val bottom = bar[3]
                    val barHeight = (bottom - top) * bars[i].value
                    if (barHeight > 0f) {
                        drawRect(
                            color = LunaAccent,
                            topLeft = Offset(x(left), y(bottom - barHeight)),
                            size = Size((right - left) * unit, barHeight * unit)
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
            // Разрядка сжимается по мере появления. Отступ слева компенсирует хвост разрядки после последней буквы.
            val spacing = 18f - 12f * title.value
            Text(
                text = "LUNA",
                color = SplashText,
                fontSize = 36.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = spacing.sp,
                modifier = Modifier.padding(start = spacing.dp).graphicsLayer { alpha = title.value }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "HI-FI PLAYER",
                color = LunaAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
                modifier = Modifier.padding(start = 4.dp).graphicsLayer { alpha = subtitle.value }
            )
        }
    }
}
