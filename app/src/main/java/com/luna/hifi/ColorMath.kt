package com.luna.hifi

import kotlin.math.abs
import kotlin.math.ceil

/** Расчёты с цветом для выбора цвета лирики. Чистый Kotlin без Android, поэтому покрыт юнит-тестами. */
object ColorMath {
    /** Минимальная воспринимаемая яркость (0..1): темнее текст на чёрном фоне уже не читается. */
    const val MIN_LUMINANCE = 0.22f

    /** HSV (оттенок 0..360, насыщенность и яркость 0..1) в непрозрачный ARGB. */
    fun hsvToArgb(hue: Float, saturation: Float, value: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r, g, b) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return argb(channel(r + m), channel(g + m), channel(b + m))
    }

    /** Непрозрачный ARGB в массив [оттенок 0..360, насыщенность 0..1, яркость 0..1]. */
    fun argbToHsv(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val hue = when {
            delta == 0f -> 0f
            max == r -> 60f * (((g - b) / delta) % 6f)
            max == g -> 60f * ((b - r) / delta + 2f)
            else -> 60f * ((r - g) / delta + 4f)
        }
        val saturation = if (max == 0f) 0f else delta / max
        return floatArrayOf((hue + 360f) % 360f, saturation, max)
    }

    /**
     * Делает цвет непрозрачным и, если он слишком тёмный для текста на чёрном, подмешивает белый ровно настолько,
     * чтобы яркость достигла [MIN_LUMINANCE]. Уже читаемые цвета не меняются.
     */
    fun ensureReadable(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val luminance = luminance(r, g, b)
        if (luminance >= MIN_LUMINANCE) return argb(r, g, b)
        val mix = (MIN_LUMINANCE - luminance) / (1f - luminance)
        fun lift(c: Int) = ceil(c + (255 - c) * mix).toInt().coerceIn(0, 255)
        return argb(lift(r), lift(g), lift(b))
    }

    /** Код вида #RRGGBB. */
    fun toHex(argb: Int): String = "#" + (argb and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')

    /** Разбирает «#RRGGBB» или «RRGGBB» (регистр не важен). Возвращает непрозрачный ARGB или null. */
    fun parseHex(text: String): Int? {
        val digits = text.trim().removePrefix("#")
        if (digits.length != 6 || !digits.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return digits.toInt(16) or (0xFF shl 24)
    }

    fun luminance(r: Int, g: Int, b: Int): Float = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f

    private fun channel(value: Float): Int = (value * 255f + 0.5f).toInt().coerceIn(0, 255)

    private fun argb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
