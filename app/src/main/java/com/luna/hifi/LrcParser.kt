package com.luna.hifi

data class LyricLine(val timeMs: Long, val text: String)

object LrcParser {
    private val stamp = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val offsetTag = Regex("\\[offset:\\s*([+-]?\\d+)\\s*]", RegexOption.IGNORE_CASE)

    fun parse(lrc: String): List<LyricLine> {
        // Per the LRC convention a positive [offset:+N] makes the lyrics appear N ms sooner.
        val offsetMs = offsetTag.find(lrc)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return buildList {
            lrc.lineSequence().forEach { raw ->
                val matches = stamp.findAll(raw).toList()
                if (matches.isEmpty()) return@forEach
                val text = stamp.replace(raw, "").trim()
                matches.forEach { match ->
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fractionRaw = match.groupValues[3]
                    val fraction = when (fractionRaw.length) {
                        1 -> (fractionRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fractionRaw.toLongOrNull() ?: 0L) * 10L
                        3 -> fractionRaw.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    val time = ((minutes * 60L + seconds) * 1000L + fraction - offsetMs).coerceAtLeast(0L)
                    add(LyricLine(time, text))
                }
            }
        }.sortedBy { it.timeMs }
    }
}
