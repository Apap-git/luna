@file:OptIn(ExperimentalLayoutApi::class)

package com.luna.hifi

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Цвет спетой части слова выбирается пользователем (LyricStyle.colorArgb), неспетая часть того же цвета,
// но бледная. Спетые строки остаются цветными, всё, что ещё впереди, приглушено серым.
private const val UNSUNG_ALPHA = 0.4f
private val IdleColor = Color(0xFF929BA8)

/**
 * Позиция трека в миллисекундах, которая обновляется на каждый кадр экрана.
 *
 * Плеер отдаёт позицию раз в ~450 мс. Для заливки слова это слишком редко: она ползла бы ступеньками.
 * Поэтому, пока трек играет, мы сами двигаем позицию вместе с кадрами по часам телефона, а каждое новое
 * значение от плеера используем для сверки: большое расхождение (перемотка, пауза) принимаем сразу,
 * маленькое подтягиваем на четверть, чтобы не было заметных рывков назад.
 *
 * Значение читай только внутри лямбд отрисовки или derivedStateOf: тогда обновление каждый кадр
 * перерисовывает только нужное и не перекомпонует весь экран. Его можно и записать (перемотка касанием по строке).
 */
@Composable
fun rememberSmoothPosition(reportedMs: Long, isPlaying: Boolean): MutableLongState {
    val position = remember { mutableLongStateOf(reportedMs) }

    // Кадровая интерполяция. Не перезапускается при каждом ответе плеера, поэтому не теряет кадры.
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            var last = SystemClock.elapsedRealtime()
            while (isActive) {
                withFrameNanos { }
                val now = SystemClock.elapsedRealtime()
                position.longValue += now - last
                last = now
            }
        }
    }

    // Сверка с плеером.
    LaunchedEffect(reportedMs) {
        val error = reportedMs - position.longValue
        position.longValue = if (!isPlaying || abs(error) > 300L) {
            reportedMs
        } else {
            position.longValue + error / 4
        }
    }
    return position
}

/**
 * Одна строка лирики.
 *
 * Все строки рисуются одинаково: слова в переносимом ряду (FlowRow). Различаются только цвет и то, что у активной
 * строки слова заливаются волной. Благодаря этому, когда строка становится активной, перенос слов не меняется
 * и список не прыгает. Активная строка чуть увеличивается (от края, к которому выровнен текст). Спетые строки
 * и их перевод остаются выбранного цвета, все будущие одинаково приглушены: следующую заранее не подсвечиваем.
 *
 * Оформление ([style]) меняется плавно: размер, жирность и интервалы перетекают за долю секунды, а смена выравнивания
 * идёт кроссфейдом. Поэтому, пока двигаешь ползунки в панели настроек, текст «живёт», а не прыгает.
 *
 * [positionProvider] читается только в фазе рисования, поэтому заливка идёт по кадрам без перекомпоновки.
 */
@Composable
fun LyricLineView(
    line: TimedLine,
    isActive: Boolean,
    isSung: Boolean,
    translation: String? = null,
    style: LyricStyle,
    positionProvider: () -> Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "lyricScale"
    )
    val lineAlpha by animateFloatAsState(
        targetValue = if (isActive || isSung) 1f else 0.55f,
        animationSpec = tween(durationMillis = 300),
        label = "lyricAlpha"
    )
    val animatedSize by animateFloatAsState(style.sizeSp, tween(durationMillis = 200), label = "lyricSize")
    val animatedWeight by animateIntAsState(style.weight, tween(durationMillis = 200), label = "lyricWeight")
    val animatedSpacing by animateFloatAsState(style.letterSpacingEm, tween(durationMillis = 200), label = "lyricSpacing")
    val animatedLineHeight by animateFloatAsState(style.lineHeight, tween(durationMillis = 200), label = "lyricLineHeight")
    // Цвет перетекает, пока крутишь колесо выбора.
    val animatedColor by animateColorAsState(Color(style.colorArgb), tween(durationMillis = 150), label = "lyricColor")

    // Спетая и текущая строки — цветом, будущие — серые. У текущей слова рисует LyricWordFill, но restColor
    // у неё уже цветной: поэтому только что спетая строка не мигает серым.
    val restColor by animateColorAsState(
        if (isActive || isSung) Color(style.colorArgb) else IdleColor,
        tween(durationMillis = 250), label = "lyricRest"
    )
    // Ещё не спетые слова текущей строки: из серого плавно в бледный оттенок выбранного цвета.
    val unsungColor by animateColorAsState(
        if (isActive) Color(style.colorArgb).copy(alpha = UNSUNG_ALPHA) else IdleColor,
        tween(durationMillis = 200), label = "lyricUnsung"
    )
    // Перевод окрашивается, когда строку начали петь, и остаётся окрашенным после.
    val translationColor by animateColorAsState(
        if (isActive || isSung) Color(style.colorArgb).copy(alpha = 0.8f) else IdleColor,
        tween(durationMillis = 250), label = "lyricTranslation"
    )

    val pivotX = when (style.align) {
        LyricAlign.START -> 0f
        LyricAlign.CENTER -> 0.5f
        LyricAlign.END -> 1f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = lineAlpha
                transformOrigin = TransformOrigin(pivotX, 0.5f)
            }
    ) {
        // Мелкий перевод над основной строкой.
        if (!translation.isNullOrBlank()) {
            Text(
                text = translation,
                color = translationColor,
                fontSize = (animatedSize * 0.62f).sp,
                textAlign = style.align.toTextAlign(),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Crossfade(
            targetState = style.align,
            modifier = Modifier.fillMaxWidth(),
            animationSpec = tween(durationMillis = 260),
            label = "lyricAlign"
        ) { align ->
            ProvideTextStyle(TextStyle(fontFamily = LyricFont)) { LyricLineContent(
                line = line,
                isActive = isActive,
                restColor = restColor,
                unsungColor = unsungColor,
                positionProvider = positionProvider,
                align = align,
                fontSize = animatedSize.sp,
                fontWeight = FontWeight(animatedWeight),
                letterSpacing = animatedSpacing.em,
                lineHeight = (animatedSize * animatedLineHeight).sp,
                color = animatedColor
            ) }
        }
    }
}

private fun LyricAlign.toHorizontal(): Alignment.Horizontal = when (this) {
    LyricAlign.START -> Alignment.Start
    LyricAlign.CENTER -> Alignment.CenterHorizontally
    LyricAlign.END -> Alignment.End
}

private fun LyricAlign.toTextAlign(): TextAlign = when (this) {
    LyricAlign.START -> TextAlign.Start
    LyricAlign.CENTER -> TextAlign.Center
    LyricAlign.END -> TextAlign.End
}

@Composable
private fun LyricLineContent(
    line: TimedLine,
    isActive: Boolean,
    restColor: Color,
    unsungColor: Color,
    positionProvider: () -> Long,
    align: LyricAlign,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    letterSpacing: TextUnit,
    lineHeight: TextUnit,
    color: Color
) {
    if (line.words.isEmpty()) {
        // Проигрыш или строка без слов.
        Text(
            text = line.text.ifBlank { "♪" },
            color = restColor,
            fontSize = fontSize,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
            lineHeight = lineHeight,
            textAlign = align.toTextAlign(),
            modifier = Modifier.fillMaxWidth()
        )
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            // Расстояние между словами около четверти размера шрифта, как обычный пробел.
            horizontalArrangement = Arrangement.spacedBy((fontSize.value * 0.26f).dp, align.toHorizontal()),
            verticalArrangement = Arrangement.Top
        ) {
            line.words.forEach { word ->
                if (isActive) {
                    LyricWordFill(
                        word = word,
                        positionProvider = positionProvider,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        letterSpacing = letterSpacing,
                        lineHeight = lineHeight,
                        color = color,
                        unsungColor = unsungColor
                    )
                } else {
                    Text(
                        text = word.text,
                        color = restColor,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        letterSpacing = letterSpacing,
                        lineHeight = lineHeight
                    )
                }
            }
        }
    }
}

/**
 * Слово активной строки. Внизу бледный текст, поверх него такой же белый, который «проявляется» слева направо
 * по мере того, как слово поётся. Край заливки мягкий (градиентная маска), а не резкая линия.
 */
@Composable
private fun LyricWordFill(
    word: LyricWord,
    positionProvider: () -> Long,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    letterSpacing: TextUnit,
    lineHeight: TextUnit,
    color: Color,
    unsungColor: Color
) {
    Box {
        Text(
            text = word.text,
            color = unsungColor,
            fontSize = fontSize,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
            lineHeight = lineHeight
        )
        Text(
            text = word.text,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
            lineHeight = lineHeight,
            modifier = Modifier
                // Отдельный слой нужен, чтобы маска (DstIn) стирала только этот текст, а не всё под ним.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    val progress = LyricTiming.wordProgress(word, positionProvider())
                    if (progress > 0f) {
                        drawContent()
                        if (progress < 1f) {
                            val width = size.width.coerceAtLeast(1f)
                            val feather = size.height * 0.7f
                            // Мягкий край: полностью видно до solidUntil, дальше плавно гаснет до fadeUntil.
                            val edge = (width + feather) * progress
                            val solidUntil = ((edge - feather) / width).coerceIn(0f, 1f)
                            val fadeUntil = (edge / width).coerceIn(0f, 1f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to Color.Black,
                                    solidUntil to Color.Black,
                                    fadeUntil to Color.Transparent,
                                    1f to Color.Transparent,
                                    startX = 0f,
                                    endX = width
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
                }
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Панель «Оформление текста»
// ---------------------------------------------------------------------------------------------

private val PanelBackground: Color get() = LunaPalette.sheet
private val ChipBackground: Color get() = LunaPalette.chip
private val TrackBackground = Color(0xFF263040)
private val PanelText = Color(0xFFF4F6F8)
private val PanelMuted = Color(0xFF929BA8)
private val OnAccent = Color(0xFF090B10)

/**
 * Панель настроек вида лирики: размер, межстрочный и межбуквенный интервалы, жирность, выравнивание.
 * Каждое изменение сразу уходит наверх ([onStyleChange]), а лирика над панелью перестраивается плавно.
 * Появление и скрытие панели анимирует вызывающая сторона (см. NowPlayingScreen).
 */
@Composable
fun LyricStylePanel(
    style: LyricStyle,
    onStyleChange: (LyricStyle) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(PanelBackground)
            // Если экран низкий, панель прокручивается, а не вытесняет лирику целиком.
            .heightIn(max = 340.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "ОФОРМЛЕНИЕ ТЕКСТА",
                color = PanelText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "СБРОС",
                    color = PanelMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onReset).padding(8.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "ГОТОВО",
                    color = LunaAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onClose).padding(8.dp)
                )
            }
        }

        StyleSliderRow(
            label = "Размер",
            valueText = "${style.sizeSp.roundToInt()} sp",
            value = style.sizeSp,
            range = LyricStyle.MIN_SIZE_SP..LyricStyle.MAX_SIZE_SP,
            onChange = { onStyleChange(style.copy(sizeSp = it)) }
        )
        StyleSliderRow(
            label = "Межстрочный",
            valueText = "%.2f".format(Locale.US, style.lineHeight),
            value = style.lineHeight,
            range = LyricStyle.MIN_LINE_HEIGHT..LyricStyle.MAX_LINE_HEIGHT,
            onChange = { onStyleChange(style.copy(lineHeight = it)) }
        )
        StyleSliderRow(
            label = "Межбуквенный",
            valueText = "%+.2f em".format(Locale.US, style.letterSpacingEm),
            value = style.letterSpacingEm,
            range = LyricStyle.MIN_SPACING_EM..LyricStyle.MAX_SPACING_EM,
            onChange = { onStyleChange(style.copy(letterSpacingEm = it)) }
        )

        Spacer(Modifier.height(4.dp))
        Text("Жирность", color = PanelMuted, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LyricStyle.WEIGHTS.forEach { weight ->
                StyleChip(
                    text = "$weight",
                    selected = style.weight == weight,
                    onClick = { onStyleChange(style.copy(weight = weight)) },
                    // Цифра в кнопке написана своей жирностью: видно, что получится.
                    textWeight = FontWeight(weight),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Выравнивание", color = PanelMuted, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                LyricAlign.START to "Слева",
                LyricAlign.CENTER to "По центру",
                LyricAlign.END to "Справа"
            ).forEach { (align, label) ->
                StyleChip(
                    text = label,
                    selected = style.align == align,
                    onClick = { onStyleChange(style.copy(align = align)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun StyleSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = PanelMuted, fontSize = 11.sp, modifier = Modifier.width(96.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = LunaAccent,
                activeTrackColor = LunaAccent,
                inactiveTrackColor = TrackBackground
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            valueText,
            color = PanelText,
            fontSize = 11.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(58.dp)
        )
    }
}

/** Кнопка-«таблетка» панели. Цвет плавно перетекает при выборе. */
@Composable
private fun StyleChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textWeight: FontWeight = FontWeight.Bold
) {
    val background by animateColorAsState(
        targetValue = if (selected) LunaAccent else ChipBackground,
        animationSpec = tween(durationMillis = 200),
        label = "chipBackground"
    )
    val content by animateColorAsState(
        targetValue = if (selected) OnAccent else PanelText,
        animationSpec = tween(durationMillis = 200),
        label = "chipContent"
    )
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = content, fontSize = 12.sp, fontWeight = textWeight, fontFamily = LyricFont)
    }
}
