@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Какой экран сейчас на виду. Порядок первых четырёх совпадает с порядком вкладок: по нему выбирается сторона анимации. */
internal enum class LunaScreen { Library, Discover, AudioLab, Settings, NowPlaying }

// Кривые из Material 3 Expressive: быстрый старт и долгое мягкое торможение при появлении, разгон при уходе.
internal val LunaEaseOut = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

internal val LunaEaseIn = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * Анимация между экранами.
 * - Вкладки: новый экран выезжает со стороны, куда ты «идёшь» (вправо по вкладкам: слева направо), старый уходит в обратную.
 * - Плеер: выезжает снизу и уезжает вниз.
 * Уходящий экран гаснет быстро, а новый проявляется чуть позже («fade through»), поэтому два экрана не наслаиваются кашей.
 */
internal fun screenTransition(from: LunaScreen, to: LunaScreen): ContentTransform {
    if (to == LunaScreen.NowPlaying) {
        val enter = slideInVertically(
            animationSpec = tween(durationMillis = 380, easing = LunaEaseOut)
        ) { it / 8 } + fadeIn(tween(durationMillis = 280, delayMillis = 70))
        return enter togetherWith fadeOut(tween(durationMillis = 140))
    }
    if (from == LunaScreen.NowPlaying) {
        val exit = slideOutVertically(
            animationSpec = tween(durationMillis = 280, easing = LunaEaseIn)
        ) { it / 8 } + fadeOut(tween(durationMillis = 150))
        return fadeIn(tween(durationMillis = 260, delayMillis = 100)) togetherWith exit
    }
    val direction = if (to.ordinal > from.ordinal) 1 else -1
    val enter = slideInHorizontally(
        animationSpec = tween(durationMillis = 340, easing = LunaEaseOut)
    ) { fullWidth -> direction * fullWidth / 6 } + fadeIn(tween(durationMillis = 240, delayMillis = 90))
    val exit = slideOutHorizontally(
        animationSpec = tween(durationMillis = 240, easing = LunaEaseIn)
    ) { fullWidth -> -direction * fullWidth / 10 } + fadeOut(tween(durationMillis = 120))
    return enter togetherWith exit
}

/** Общий ключ обложки: по нему Compose понимает, какую обложку в капсуле и на экране плеера «склеить». */
internal const val CoverSharedKey = "luna-cover"

/**
 * Форма обложки зависит от её размера. Маленькая (как в капсуле, 46dp) это круг,
 * большая (на экране плеера) это скруглённый квадрат. Пока обложка летит и растёт,
 * радиус плавно меняется вместе с размером, поэтому круг перетекает в квадрат без щелчка.
 */
internal object CoverMorphShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = minOf(size.width, size.height)
        val small = with(density) { 46.dp.toPx() }
        val large = with(density) { 240.dp.toPx() }
        val bigRadius = with(density) { 20.dp.toPx() }
        // 0 = размер капсулы (круг), 1 = уже крупная обложка (скруглённый квадрат)
        val t = ((side - small) / (large - small)).coerceIn(0f, 1f)
        val radius = (side / 2f) * (1f - t) + bigRadius * t
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, radius, radius))
    }
}
