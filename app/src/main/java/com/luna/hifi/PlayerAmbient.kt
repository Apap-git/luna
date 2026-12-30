@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

// Если обложки нет или она чёрно-белая: спокойный холодный оттенок вместо кислотного.
private val NeutralGlow = Color(0xFF3B4658)

/**
 * Достаёт из обложки один выразительный цвет для свечения. Без библиотеки Palette:
 * уменьшаем обложку до 48x48, выкидываем серые и тёмные пиксели, делим остальные на 12 цветовых «корзин»
 * по оттенку (вес = насыщенность * яркость) и берём самую весомую. Потом подтягиваем насыщенность и яркость,
 * чтобы свечение смотрелось хорошо и на тёмной, и на светлой обложке. Возвращает null, если цвета нет.
 */
private suspend fun extractCoverColor(context: Context, uri: Uri): Color? = withContext(Dispatchers.IO) {
    try {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(48)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request)
        val drawable = (result as? SuccessResult)?.drawable ?: return@withContext null
        val bitmap = drawable.toBitmap(48, 48)
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val weight = FloatArray(12)
        val sumR = FloatArray(12)
        val sumG = FloatArray(12)
        val sumB = FloatArray(12)
        val hsv = FloatArray(3)
        for (p in pixels) {
            if (android.graphics.Color.alpha(p) < 200) continue
            android.graphics.Color.colorToHSV(p, hsv)
            if (hsv[1] < 0.22f || hsv[2] < 0.20f) continue
            val pixelWeight = hsv[1] * hsv[2]
            val bucket = (hsv[0] / 30f).toInt().coerceIn(0, 11)
            weight[bucket] += pixelWeight
            sumR[bucket] += android.graphics.Color.red(p) * pixelWeight
            sumG[bucket] += android.graphics.Color.green(p) * pixelWeight
            sumB[bucket] += android.graphics.Color.blue(p) * pixelWeight
        }

        var best = -1
        var bestWeight = 0f
        for (i in 0 until 12) {
            if (weight[i] > bestWeight) {
                bestWeight = weight[i]
                best = i
            }
        }
        if (best < 0) return@withContext null

        val r = (sumR[best] / weight[best]).toInt().coerceIn(0, 255)
        val g = (sumG[best] / weight[best]).toInt().coerceIn(0, 255)
        val b = (sumB[best] / weight[best]).toInt().coerceIn(0, 255)
        android.graphics.Color.RGBToHSV(r, g, b, hsv)
        hsv[1] = hsv[1].coerceIn(0.45f, 0.9f)
        hsv[2] = hsv[2].coerceIn(0.55f, 0.95f)
        Color(android.graphics.Color.HSVToColor(hsv))
    } catch (e: Exception) {
        null
    }
}

/**
 * Фон экрана плеера: размытая обложка, мягкое свечение её главного цвета, которое медленно дрейфует,
 * и затемнение к низу, чтобы кнопки и текст читались. При смене трека обложка и цвет перетекают друг в друга.
 * Лайм остаётся акцентом кнопок и ползунков, а фон подкрашивается от обложки.
 */
@Composable
internal fun PlayerAmbient(artworkUri: Uri?, visible: Boolean) {
    val context = LocalContext.current

    var tint by remember { mutableStateOf(NeutralGlow) }
    LaunchedEffect(artworkUri) {
        tint = if (artworkUri == null) NeutralGlow else (extractCoverColor(context, artworkUri) ?: NeutralGlow)
    }
    val animatedTint by animateColorAsState(
        targetValue = tint,
        animationSpec = tween(durationMillis = 900),
        label = "ambientTint"
    )
    val ambientAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "ambientAlpha"
    )

    // Когда плеер закрыт и фон уже погас, он вообще не рисуется и не тратит батарею.
    if (ambientAlpha > 0.001f) {
        Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = ambientAlpha }) {
            // Размытие через RenderEffect есть только с Android 12 (API 31). Ниже рисуем одно свечение без картинки.
            if (Build.VERSION.SDK_INT >= 31) {
                Crossfade(
                    targetState = artworkUri,
                    animationSpec = tween(durationMillis = 700),
                    label = "ambientCover"
                ) { uri ->
                    if (uri != null) {
                        // Достаточно крошечной копии обложки: после растягивания и размытия разницы не видно, а работы в разы меньше.
                        val request = remember(uri) {
                            ImageRequest.Builder(context).data(uri).size(192).build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(24.dp)
                                .graphicsLayer { alpha = 0.5f }
                        )
                    }
                }
            }

            // Свечение: большое радиальное пятно цвета обложки, которое очень медленно плывёт по экрану.
            val drift = rememberInfiniteTransition(label = "ambientDrift")
            val driftProgress by drift.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 18000, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "ambientDriftProgress"
            )
            Box(
                modifier = Modifier.fillMaxSize().drawBehind {
                    val center = Offset(
                        x = size.width * (0.25f + 0.5f * driftProgress),
                        y = size.height * (0.16f + 0.12f * driftProgress)
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(animatedTint.copy(alpha = 0.5f), animatedTint.copy(alpha = 0f)),
                            center = center,
                            radius = maxOf(size.width, size.height) * 0.8f
                        )
                    )
                }
            )

            // Затемнение к низу: сверху виден цвет, снизу плавно переходит в фон приложения.
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Background.copy(alpha = 0f),
                        0.45f to Background.copy(alpha = 0.55f),
                        1f to Background
                    )
                )
            )
        }
    }
}
