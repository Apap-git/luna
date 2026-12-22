package com.luna.hifi

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// Радуга по кругу. Начинается справа (3 часа) и идёт по часовой стрелке, как и угол касания.
private val HueColors = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00), Color(0xFF00FFFF),
    Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000)
)
private val WheelDiameter = 240.dp
private val RingWidth = 34.dp
/** Ниже этой яркости ползунок не опускает: цвет на чёрном фоне стал бы нечитаемым. */
private const val MIN_PICKER_VALUE = 0.45f

private val WheelText = Color(0xFFF4F6F8)
private val WheelMuted = Color(0xFF929BA8)

/** Маленький кружок рядом с «Aa»: радуга от центра, а в середине точка текущего цвета лирики. */
@Composable
fun RainbowDot(color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Canvas(
        modifier = modifier
            .pressScale(source, 0.75f)
            .size(20.dp)
            .clip(CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .semantics { contentDescription = "Цвет лирики" }
    ) {
        drawCircle(brush = Brush.sweepGradient(HueColors))
        drawCircle(color = LunaPalette.background, radius = size.minDimension * 0.30f)
        drawCircle(color = color, radius = size.minDimension * 0.22f)
    }
}

/**
 * Выбор цвета лирики. Открывается «из кружка»: всё окно растёт из точки [anchor] пружиной и так же
 * сворачивается обратно. Внутри кольцо оттенков с кодом цвета в центре, ползунки насыщенности и яркости,
 * ввод кода вручную и копирование кода тапом.
 *
 * Оттенок, насыщенность и яркость держим отдельно от самого цвета: иначе у белого и серого «потерялся» бы оттенок.
 */
@Composable
fun ColorWheelOverlay(
    open: Boolean,
    anchor: Offset,
    colorArgb: Int,
    onColorChange: (Int) -> Unit,
    onClose: () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "colorWheel"
    )
    // Закрыто и уже доиграло: ничего не рисуем, и при следующем открытии состояние начнётся с сохранённого цвета.
    if (!open && progress < 0.02f) return

    val initial = remember { ColorMath.argbToHsv(colorArgb) }
    var hue by remember { mutableFloatStateOf(initial[0]) }
    var saturation by remember { mutableFloatStateOf(initial[1]) }
    // Яркость берём настоящую (не подтягиваем к минимуму ползунка), чтобы код в центре совпадал с цветом лирики.
    var value by remember { mutableFloatStateOf(initial[2]) }
    var hexInput by remember { mutableStateOf(ColorMath.toHex(colorArgb)) }
    var copied by remember { mutableStateOf(false) }
    val currentOnColorChange by rememberUpdatedState(onColorChange)
    val context = LocalContext.current

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    fun applyHsv(newHue: Float, newSaturation: Float, newValue: Float) {
        hue = newHue
        saturation = newSaturation
        value = newValue
        val color = ColorMath.ensureReadable(ColorMath.hsvToArgb(newHue, newSaturation, newValue))
        hexInput = ColorMath.toHex(color)
        currentOnColorChange(color)
    }

    /** Выбор по кольцу: у почти белого цвета оттенок не виден, поэтому сразу добавляем насыщенности. */
    fun pickHue(newHue: Float) {
        applyHsv(newHue, if (saturation < 0.15f) 0.85f else saturation, value)
    }

    fun adopt(argb: Int) {
        val hsv = ColorMath.argbToHsv(argb)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        currentOnColorChange(argb)
    }

    val shown = Color(ColorMath.ensureReadable(ColorMath.hsvToArgb(hue, saturation, value)))

    Box(modifier = Modifier.fillMaxSize()) {
        // Затемнение: тап мимо окна закрывает его.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.72f))
                .pointerInput(Unit) { detectTapGestures { onClose() } }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Масштаб вокруг кружка: окно «вырастает» из него и приезжает в центр.
                    val scale = 0.06f + 0.94f * progress
                    scaleX = scale
                    scaleY = scale
                    alpha = (progress * 2f).coerceIn(0f, 1f)
                    if (size.width > 0f && size.height > 0f) {
                        transformOrigin = TransformOrigin(
                            (anchor.x / size.width).coerceIn(0f, 1f),
                            (anchor.y / size.height).coerceIn(0f, 1f)
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(LunaPalette.sheet)
                    .border(1.dp, LunaPalette.panelLight, RoundedCornerShape(28.dp))
                    // Тапы по самому окну не должны проваливаться в затемнение и закрывать его.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(WheelDiameter)
                        .pointerInput(Unit) {
                            detectTapGestures { point ->
                                if (isOnRing(point, size.width.toFloat(), RingWidth.toPx(), 14.dp.toPx())) {
                                    pickHue(angleOf(point, size.width.toFloat()))
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            var onRing = false
                            detectDragGestures(
                                onDragStart = { point ->
                                    onRing = isOnRing(point, size.width.toFloat(), RingWidth.toPx(), 14.dp.toPx())
                                },
                                onDrag = { change, _ ->
                                    if (onRing) {
                                        change.consume()
                                        pickHue(angleOf(change.position, size.width.toFloat()))
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ring = RingWidth.toPx()
                        val radius = (size.minDimension - ring) / 2f
                        drawCircle(brush = Brush.sweepGradient(HueColors), radius = radius, style = Stroke(width = ring))
                        val angle = (hue * (Math.PI / 180.0)).toFloat()
                        val marker = Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius)
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.45f),
                            radius = ring * 0.42f,
                            center = marker,
                            style = Stroke(width = 6.dp.toPx())
                        )
                        drawCircle(color = Color.White, radius = ring * 0.42f, center = marker, style = Stroke(width = 3.dp.toPx()))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(shown))
                        Spacer(Modifier.height(8.dp))
                        // Код цвета в центре. Тап копирует его в буфер обмена.
                        Text(
                            text = ColorMath.toHex(ColorMath.ensureReadable(ColorMath.hsvToArgb(hue, saturation, value))),
                            color = WheelText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("LUNA color", hexInput))
                                copied = true
                            }
                        )
                        Text(
                            text = if (copied) "Скопировано" else "тап, чтобы скопировать",
                            color = if (copied) LunaAccent else WheelMuted,
                            fontSize = 10.sp
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                GradientSlider(
                    label = "Насыщенность",
                    fraction = saturation,
                    colors = listOf(
                        Color(ColorMath.hsvToArgb(hue, 0f, value)),
                        Color(ColorMath.hsvToArgb(hue, 1f, value))
                    ),
                    thumbColor = shown,
                    onFraction = { applyHsv(hue, it, value) }
                )
                Spacer(Modifier.height(10.dp))
                GradientSlider(
                    label = "Яркость",
                    fraction = (value - MIN_PICKER_VALUE) / (1f - MIN_PICKER_VALUE),
                    colors = listOf(
                        Color(ColorMath.hsvToArgb(hue, saturation, MIN_PICKER_VALUE)),
                        Color(ColorMath.hsvToArgb(hue, saturation, 1f))
                    ),
                    thumbColor = shown,
                    onFraction = { applyHsv(hue, saturation, MIN_PICKER_VALUE + it * (1f - MIN_PICKER_VALUE)) }
                )

                Spacer(Modifier.height(12.dp))
                // Ввод кода вручную. Как только набраны все 6 знаков, цвет применяется.
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { text ->
                        hexInput = text.take(7)
                        val parsed = ColorMath.parseHex(text)
                        if (parsed != null) adopt(ColorMath.ensureReadable(parsed))
                    },
                    label = { Text("HEX") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.width(170.dp)
                )

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "БЕЛЫЙ",
                        color = WheelMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable {
                                adopt(LyricStyle.DEFAULT_COLOR)
                                hexInput = ColorMath.toHex(LyricStyle.DEFAULT_COLOR)
                            }
                            .padding(10.dp)
                    )
                    Text(
                        "ГОТОВО",
                        color = LunaAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onClose).padding(10.dp)
                    )
                }
            }
        }
    }
}

/** Ползунок с градиентной дорожкой: видно, какой цвет получится в каждой точке. */
@Composable
private fun GradientSlider(
    label: String,
    fraction: Float,
    colors: List<Color>,
    thumbColor: Color,
    onFraction: (Float) -> Unit
) {
    val currentOnFraction by rememberUpdatedState(onFraction)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = WheelMuted, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .semantics { contentDescription = label }
                .pointerInput(Unit) {
                    detectTapGestures { point -> currentOnFraction(sliderFraction(point.x, size.width.toFloat(), size.height.toFloat())) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        currentOnFraction(sliderFraction(change.position.x, size.width.toFloat(), size.height.toFloat()))
                    }
                }
        ) {
            val radius = size.height / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(colors),
                topLeft = Offset(0f, size.height * 0.22f),
                size = Size(size.width, size.height * 0.56f),
                cornerRadius = CornerRadius(size.height * 0.28f)
            )
            val x = radius + (size.width - 2f * radius) * fraction.coerceIn(0f, 1f)
            drawCircle(color = Color.White, radius = radius * 0.92f, center = Offset(x, radius))
            drawCircle(color = thumbColor, radius = radius * 0.64f, center = Offset(x, radius))
        }
    }
}

/** Доля 0..1 для касания по ползунку: крайние положения ползунка отступают от краёв на его радиус. */
private fun sliderFraction(x: Float, width: Float, height: Float): Float {
    val radius = height / 2f
    val track = width - 2f * radius
    return if (track <= 0f) 0f else ((x - radius) / track).coerceIn(0f, 1f)
}

/** Угол точки относительно центра квадрата со стороной [side], 0..360, по часовой стрелке от «3 часов». */
private fun angleOf(point: Offset, side: Float): Float {
    val degrees = Math.toDegrees(atan2((point.y - side / 2f).toDouble(), (point.x - side / 2f).toDouble())).toFloat()
    return (degrees + 360f) % 360f
}

/** Попало ли касание на кольцо (с небольшим запасом [slack] по обе стороны). */
private fun isOnRing(point: Offset, side: Float, ringWidth: Float, slack: Float): Boolean {
    val dx = point.x - side / 2f
    val dy = point.y - side / 2f
    val distance = sqrt(dx * dx + dy * dy)
    val outer = side / 2f
    return distance >= outer - ringWidth - slack && distance <= outer + slack
}
