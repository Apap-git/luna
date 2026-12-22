package com.luna.hifi

/** Выравнивание текста лирики. */
enum class LyricAlign { START, CENTER, END }

/**
 * Оформление лирики, которое настраивается панелью «Оформление текста» в плеере.
 * Чистый Kotlin без Android: сохраняет AppPreferences, рисует LyricsView, правила допустимых значений покрыты тестами.
 *
 * Значения по умолчанию задают крупную жирную подачу: большой текст насыщенного начертания, выровненный по левому краю.
 */
data class LyricStyle(
    /** Размер текста в sp. */
    val sizeSp: Float = 26f,
    /** Жирность: 300..800 с шагом 100. */
    val weight: Int = 800,
    /** Межстрочный интервал как множитель размера текста. */
    val lineHeight: Float = 1.3f,
    /** Межбуквенный интервал в em (доля размера текста). */
    val letterSpacingEm: Float = 0f,
    val align: LyricAlign = LyricAlign.START,
    /** Цвет спетых слов (ARGB). Неспетые слова того же цвета, но бледные. */
    val colorArgb: Int = DEFAULT_COLOR
) {
    /** Приводит значения к допустимым: на случай мусора в настройках или старых значений. */
    fun coerced(): LyricStyle = copy(
        sizeSp = sizeSp.coerceIn(MIN_SIZE_SP, MAX_SIZE_SP),
        weight = ((weight + 50) / 100 * 100).coerceIn(MIN_WEIGHT, MAX_WEIGHT),
        lineHeight = lineHeight.coerceIn(MIN_LINE_HEIGHT, MAX_LINE_HEIGHT),
        letterSpacingEm = letterSpacingEm.coerceIn(MIN_SPACING_EM, MAX_SPACING_EM),
        colorArgb = ColorMath.ensureReadable(colorArgb)
    )

    companion object {
        /** Белый по умолчанию. */
        const val DEFAULT_COLOR: Int = 0xFFF4F6F8.toInt()
        const val MIN_SIZE_SP = 16f
        const val MAX_SIZE_SP = 40f
        const val MIN_WEIGHT = 300
        const val MAX_WEIGHT = 800
        const val MIN_LINE_HEIGHT = 1.0f
        const val MAX_LINE_HEIGHT = 1.9f
        const val MIN_SPACING_EM = -0.02f
        const val MAX_SPACING_EM = 0.08f

        /** Доступные значения жирности для кнопок панели. */
        val WEIGHTS = listOf(300, 400, 500, 600, 700, 800)
    }
}
