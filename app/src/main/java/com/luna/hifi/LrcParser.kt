package com.luna.hifi

/**
 * Слово строки с точными таймингами. Бывает только у лирики в «расширенном» формате LRC
 * (метки <мм:сс.хх> прямо перед словами). У обычной лирики из LRCLIB слов нет, их тайминги считает LyricTiming.
 */
data class LyricWord(val startMs: Long, val endMs: Long, val text: String)

/**
 * Строка лирики. [words] пуст, если в строке нет пословных меток (так выглядит обычный LRC),
 * поэтому `LyricLine(1000, "text")` по-прежнему равно разобранной обычной строке.
 */
data class LyricLine(val timeMs: Long, val text: String, val words: List<LyricWord> = emptyList())

object LrcParser {
    private val stamp = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    // Пословная метка расширенного LRC: <00:12.34>
    private val wordStamp = Regex("<(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?>")
    private val offsetTag = Regex("\\[offset:\\s*([+-]?\\d+)\\s*]", RegexOption.IGNORE_CASE)

    fun parse(lrc: String): List<LyricLine> {
        // Per the LRC convention a positive [offset:+N] makes the lyrics appear N ms sooner.
        val offsetMs = offsetTag.find(lrc)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return buildList {
            lrc.lineSequence().forEach { raw ->
                val matches = stamp.findAll(raw).toList()
                if (matches.isEmpty()) return@forEach
                val body = stamp.replace(raw, "")
                // Пословные тайминги берём, только если у строки одна метка времени:
                // при нескольких (повтор припева) абсолютные метки слов относились бы к разным местам песни.
                val words = if (matches.size == 1) parseWords(body, offsetMs) else emptyList()
                val text = if (words.isNotEmpty()) {
                    words.joinToString(" ") { it.text }
                } else {
                    wordStamp.replace(body, "").trim()
                }
                matches.forEach { match ->
                    add(LyricLine(toMs(match, offsetMs), text, words))
                }
            }
        }.sortedBy { it.timeMs }
    }

    private fun toMs(match: MatchResult, offsetMs: Long): Long {
        val minutes = match.groupValues[1].toLongOrNull() ?: 0L
        val seconds = match.groupValues[2].toLongOrNull() ?: 0L
        val fractionRaw = match.groupValues[3]
        val fraction = when (fractionRaw.length) {
            1 -> (fractionRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fractionRaw.toLongOrNull() ?: 0L) * 10L
            3 -> fractionRaw.toLongOrNull() ?: 0L
            else -> 0L
        }
        return ((minutes * 60L + seconds) * 1000L + fraction - offsetMs).coerceAtLeast(0L)
    }

    /**
     * Разбор тела строки вида `<00:12.00>Hello <00:12.50>world <00:13.10>`.
     * Слово длится до следующей метки; последняя метка без текста после неё задаёт конец последнего слова.
     * Если слово разбито на слоги метками без пробела между ними (`<..>Hel<..>lo `), слоги склеиваются в одно слово.
     */
    private fun parseWords(body: String, offsetMs: Long): List<LyricWord> {
        val tags = wordStamp.findAll(body).toList()
        if (tags.isEmpty()) return emptyList()

        val result = mutableListOf<LyricWord>()
        val pending = StringBuilder()
        var wordStart = 0L
        var wordEnd = 0L

        fun flush() {
            val word = pending.toString().trim()
            if (word.isNotEmpty()) result.add(LyricWord(wordStart, maxOf(wordEnd, wordStart), word))
            pending.setLength(0)
        }

        tags.forEachIndexed { i, tag ->
            val start = toMs(tag, offsetMs)
            val next = tags.getOrNull(i + 1)
            val chunk = body.substring(tag.range.last + 1, next?.range?.first ?: body.length)
            val end = next?.let { toMs(it, offsetMs) } ?: start

            if (chunk.isBlank()) {
                // Пустой кусок это закрывающая метка: она показывает, где закончилось предыдущее слово.
                if (pending.isNotEmpty()) {
                    wordEnd = start
                    flush()
                }
                return@forEachIndexed
            }
            // Пробел в начале куска значит, что предыдущее слово закончилось.
            if (pending.isNotEmpty() && chunk.first().isWhitespace()) flush()
            if (pending.isEmpty()) wordStart = start
            pending.append(chunk.trim())
            wordEnd = end
            // Пробел в конце куска значит, что слово закончилось.
            if (chunk.last().isWhitespace()) flush()
        }
        flush()
        return result
    }
}
