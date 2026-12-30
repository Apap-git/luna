package com.luna.hifi

import java.net.URLDecoder

private val PERCENT = Regex("%[0-9A-Fa-f]{2}")

/** Раскодирует имена вида %5BCOVER%5D+Song. Названия без %XX не трогает. */
fun decodeTrackName(raw: String): String =
    if (!PERCENT.containsMatchIn(raw)) raw
    else runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

/** audio/x-flac -> FLAC, audio/mpeg -> MP3. */
fun formatLabel(mime: String?): String =
    when (val sub = mime.orEmpty().substringAfter('/').lowercase().removePrefix("x-")) {
        "mpeg" -> "MP3"
        "mp4", "mp4a-latm" -> "M4A"
        "vnd.wave", "wave" -> "WAV"
        "dsf", "dff", "dsd" -> "DSD"
        else -> sub.uppercase()
    }

/** Форматы без потерь: только их стоит отмечать значком в списке. */
fun isLosslessFormat(label: String): Boolean = label in setOf("FLAC", "WAV", "DSD", "ALAC", "AIFF")

/** Переводим только строки, где кириллицы меньше половины букв. */
fun needsTranslation(line: String): Boolean {
    val letters = line.count { it.isLetter() }
    val cyrillic = line.count { it in '\u0400'..'\u04FF' }
    return letters > 0 && cyrillic * 2 < letters
}
