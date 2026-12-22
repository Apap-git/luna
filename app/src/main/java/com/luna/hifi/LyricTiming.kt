package com.luna.hifi

/** Строка лирики, готовая к показу по словам: у каждого слова есть своё время начала и конца. */
data class TimedLine(
    /** Время метки строки в LRC. По нему строка становится активной и по нему работает перемотка касанием. */
    val startMs: Long,
    /** Когда допето последнее слово. До этого момента на следующую строку не переходим. */
    val endMs: Long,
    val text: String,
    val words: List<LyricWord>,
    /** true: тайминги слов посчитаны приблизительно, false: взяты из пословных меток LRC. */
    val estimated: Boolean
)

/**
 * Превращает строки LRC во строки с таймингами слов. Чистый Kotlin без Android, поэтому покрыт обычными юнит-тестами.
 *
 * Откуда берутся тайминги:
 *  - если в LRC есть пословные метки <мм:сс.хх>, используем их как есть;
 *  - иначе в LRC есть только время начала строки, и время слов оцениваем сами:
 *    делим время строки между словами пропорционально их длине.
 *    Две защиты от кривых результатов:
 *     1. слова не растягиваются на паузу до следующей строки: предел [MS_PER_CHAR_MAX] мс на символ
 *        (иначе 3 слова перед 10-секундным проигрышем «пелись» бы 10 секунд);
 *     2. слова не заходят на следующую строку: уходим в [FILL_RATIO] окна строки.
 */
object LyricTiming {
    /** Дольше этого на один символ слова не тянем: примерно 7 символов в секунду, медленная баллада. */
    const val MS_PER_CHAR_MAX = 140L
    /** Доля времени до следующей строки, которой можно пользоваться (остальное оставляем как дыхание перед следующей строкой). */
    const val FILL_RATIO = 0.94
    /** Если следующей строки нет и длительность трека неизвестна. */
    const val FALLBACK_LINE_MS = 5_000L
    /** Насколько настоящие тайминги слов могут заходить за начало следующей строки (подпевки, наложение). */
    const val OVERLAP_LIMIT_MS = 1_200L

    fun build(lines: List<LyricLine>, durationMs: Long): List<TimedLine> =
        lines.mapIndexed { index, line ->
            val nextStart = lines.getOrNull(index + 1)?.timeMs
                ?: if (durationMs > line.timeMs) durationMs else line.timeMs + FALLBACK_LINE_MS
            val window = (nextStart - line.timeMs).coerceAtLeast(0L)
            if (line.words.isNotEmpty()) realLine(line, nextStart, window) else estimatedLine(line, window)
        }

    private fun estimatedLine(line: LyricLine, window: Long): TimedLine {
        val tokens = line.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        // Пустая строка (проигрыш, ♪): слов нет, показываем как есть.
        if (tokens.isEmpty()) return TimedLine(line.timeMs, line.timeMs, line.text, emptyList(), true)

        // Вес слова: его длина плюс пробел после него. Так короткие слова не получают лишнего времени.
        val weights = tokens.map { (it.length + 1).toLong() }
        val totalWeight = weights.sum()
        val singMs = minOf(totalWeight * MS_PER_CHAR_MAX, (window * FILL_RATIO).toLong()).coerceAtLeast(0L)

        var before = 0L
        val words = tokens.mapIndexed { i, token ->
            val start = line.timeMs + singMs * before / totalWeight
            before += weights[i]
            val end = line.timeMs + singMs * before / totalWeight
            LyricWord(start, end, token)
        }
        return TimedLine(line.timeMs, words.last().endMs, line.text, words, true)
    }

    private fun realLine(line: LyricLine, nextStart: Long, window: Long): TimedLine {
        val limit = nextStart + OVERLAP_LIMIT_MS
        val source = line.words
        val words = source.mapIndexed { i, word ->
            val start = word.startMs
            // Конец неизвестен (последнее слово без закрывающей метки): оцениваем по длине, но не дальше окна строки.
            val end = if (word.endMs > word.startMs) {
                word.endMs
            } else {
                source.getOrNull(i + 1)?.startMs
                    ?: (start + minOf(word.text.length * MS_PER_CHAR_MAX, (window * FILL_RATIO).toLong()))
            }
            LyricWord(start, end.coerceIn(start, maxOf(start, limit)), word.text)
        }
        return TimedLine(line.timeMs, words.last().endMs, line.text, words, false)
    }

    /**
     * Номер активной строки на позиции [positionMs], или -1, если первая строка ещё не началась.
     * Берём последнюю начавшуюся строку, но не уходим с предыдущей, пока в ней не допето последнее слово.
     */
    fun activeLine(lines: List<TimedLine>, positionMs: Long): Int {
        var low = 0
        var high = lines.size - 1
        var index = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].startMs <= positionMs) {
                index = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        while (index > 0 && positionMs < lines[index - 1].endMs) index--
        return index
    }

    /** Доля слова, которая уже спета: 0..1. */
    fun wordProgress(word: LyricWord, positionMs: Long): Float = when {
        positionMs <= word.startMs -> 0f
        positionMs >= word.endMs -> 1f
        else -> (positionMs - word.startMs).toFloat() / (word.endMs - word.startMs).toFloat()
    }
}
