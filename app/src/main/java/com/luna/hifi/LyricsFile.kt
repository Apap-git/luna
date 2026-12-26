package com.luna.hifi

import java.util.Locale

/** Читает пословную разметку LRCLIB (Lyricsfile, YAML) и переводит её в расширенный LRC для LrcParser. */
object LyricsFile {
    private class Item {
        var text = ""
        var start: Long? = null
        var end: Long? = null
        val words = mutableListOf<Item>()
    }

    private val flow = Regex("""(\w+)\s*:\s*('(?:[^']|'')*'|"(?:\\.|[^"\\])*"|[^,}]*)""")

    /** null, если пословных таймингов нет или формат не распознан. */
    fun toEnhancedLrc(yaml: String): String? {
        val lines = mutableListOf<Item>()
        var inLines = false
        var lineDash = -1
        var wordDash = -1
        var line: Item? = null
        var word: Item? = null
        var offset = 0L
        for (raw in yaml.lineSequence()) {
            val body = raw.trimStart()
            if (body.isEmpty() || body.startsWith("#")) continue
            val indent = raw.length - body.length
            if (body.startsWith("offset_ms:")) {
                offset = value(body.substringAfter(':')).toLongOrNull() ?: 0L
                continue
            }
            if (!inLines) {
                inLines = indent == 0 && body.startsWith("lines:")
                continue
            }
            val dash = body.startsWith("- ")
            if (indent == 0 && !dash) break
            val content = if (dash) body.drop(2).trim() else body
            if (dash) {
                if (lineDash < 0) lineDash = indent
                if (indent <= lineDash) {
                    line = Item().also { lines.add(it) }
                    word = null
                } else {
                    wordDash = indent
                    word = Item().also { line?.words?.add(it) }
                }
            } else if (word != null && indent <= wordDash) {
                word = null
            }
            val target = word ?: line ?: continue
            if (content.startsWith("{")) {
                flow.findAll(content).forEach { set(target, it.groupValues[1], it.groupValues[2]) }
            } else {
                set(target, content.substringBefore(':'), content.substringAfter(':', ""))
            }
        }
        if (lines.none { it.words.isNotEmpty() }) return null

        return buildString {
            if (offset != 0L) append("[offset:$offset]\n")
            for (item in lines) {
                val start = item.start ?: continue
                append('[').append(stamp(start)).append(']')
                if (item.words.isEmpty()) append(item.text)
                item.words.forEachIndexed { i, w ->
                    append('<').append(stamp(w.start ?: start)).append('>').append(w.text)
                    // Метка конца только на границе слова, иначе разорвутся слоги.
                    if (i == item.words.lastIndex || w.text.endsWith(' ')) {
                        val end = w.end ?: item.words.getOrNull(i + 1)?.start ?: item.end
                        if (end != null) append('<').append(stamp(end)).append('>')
                    }
                }
                append('\n')
            }
        }
    }

    private fun set(item: Item, key: String, raw: String) {
        when (key.trim()) {
            "text" -> item.text = value(raw)
            "start_ms" -> item.start = value(raw).toLongOrNull()
            "end_ms" -> item.end = value(raw).toLongOrNull()
        }
    }

    private fun value(raw: String): String {
        val v = raw.trim()
        return when {
            v.startsWith("'") -> v.removeSurrounding("'").replace("''", "'")
            v.startsWith("\"") -> v.removeSurrounding("\"").replace("\\\"", "\"").replace("\\\\", "\\")
            else -> v
        }
    }

    private fun stamp(ms: Long): String =
        String.format(Locale.US, "%02d:%02d.%03d", ms / 60_000, ms / 1000 % 60, ms % 1000)
}
