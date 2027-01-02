package com.luna.hifi

import kotlin.math.abs

data class Candidate(val artist: String, val title: String, val album: String, val durationMs: Long, val coverUrl: String)
enum class Match { NONE, MAYBE, SURE }

/** Офлайн-чистка «кривых» имён и сверка с результатами поиска. Без Android, проверяется тестами. */
object TrackMatch {
    private val SITE = Regex("(?i)[\\[(]?\\b(www\\.)?[a-z0-9-]+\\.(ru|com|net|org|me|cc|fm|tm|biz)\\b[\\])]?")
    private val NUMBER = Regex("^\\s*\\d{1,3}\\s*[.)_-]\\s*")
    private val TOPIC = Regex("(?i)\\s*-\\s*topic\\s*$")
    private val JUNK = Regex("(?i)[\\[(][^\\])]*(official|video|audio|lyrics|kbps|клип)[^\\])]*[\\])]")
    private val EXTRA = Regex("(?i)[\\[(](feat|ft|remaster)[^\\])]*[\\])]")
    private val COMPILATION = Regex("(?i)best|hits|greatest|collection|сборник|хиты|лучш")
    private val VERSIONS = listOf("remix", "remiks", "live", "slowed", "speed", "sped", "nightcore", "acoustic", "instrumental", "cover", "karaoke")
    private const val RU = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя"
    private val EN = "a,b,v,g,d,e,e,zh,z,i,y,k,l,m,n,o,p,r,s,t,u,f,h,ts,ch,sh,sch,,y,,e,yu,ya".split(",")

    fun isMessy(artist: String, title: String): Boolean =
        artist == UNKNOWN_ARTIST || TOPIC.containsMatchIn(artist) || '_' in artist || '_' in title ||
            NUMBER.containsMatchIn(title) || SITE.containsMatchIn("$artist $title")

    /** Возвращает (артист, название). */
    fun clean(artist: String, title: String): Pair<String, String> {
        fun tidy(s: String) = s.replace('_', ' ').replace(SITE, " ").replace(JUNK, " ").replace(Regex("\\s+"), " ").trim(' ', '-')
        var a = if (artist == UNKNOWN_ARTIST) "" else tidy(artist.replace(TOPIC, ""))
        var t = tidy(title.replace(NUMBER, ""))
        if (" - " in t) {
            val left = t.substringBefore(" - ")
            if (a.isEmpty() || words(left) == words(a)) { a = left; t = t.substringAfter(" - ") }
        }
        return a.trim() to t.trim()
    }

    /** Слова в латинице, поэтому Kino и Кино совпадают. */
    fun words(s: String): Set<String> = buildString {
        for (c in s.lowercase()) {
            val i = RU.indexOf(c)
            if (i >= 0) append(EN[i]) else append(if (c.isLetterOrDigit()) c else ' ')
        }
    }.split(' ').filter { it.isNotEmpty() }.toSet()

    fun rate(artist: String, title: String, durationMs: Long, c: Candidate): Match {
        val mine = words("$artist $title")
        val myTitle = words(title)
        val theirTitle = words(c.title.replace(EXTRA, ""))
        val theirArtist = words(c.artist)
        if (theirTitle.isEmpty() || !mine.containsAll(theirTitle)) return Match.NONE
        val theirFull = words(c.title)
        if (VERSIONS.any { (it in myTitle) != (it in theirFull) }) return Match.NONE
        val diff = if (durationMs > 0) abs(durationMs - c.durationMs) else 0L
        val artistOk = theirArtist.isNotEmpty() && mine.containsAll(theirArtist)
        if (diff > 10_000 || (!artistOk && artist.isNotEmpty() && diff > 2_000)) return Match.NONE
        val leftover = mine - theirTitle - theirArtist - setOf("feat", "ft")
        return if (artistOk && leftover.isEmpty() && diff <= 3_000) Match.SURE else Match.MAYBE
    }

    fun best(artist: String, title: String, durationMs: Long, list: List<Candidate>): Pair<Candidate, Match>? =
        list.map { it to rate(artist, title, durationMs, it) }.filter { it.second != Match.NONE }
            .maxWithOrNull(compareBy<Pair<Candidate, Match>>(
                { it.second }, { !COMPILATION.containsMatchIn(it.first.album) }, { -abs(it.first.durationMs - durationMs) }))

    fun sameVersion(a: String, b: String): Boolean {
        val x = words(a)
        val y = words(b)
        return VERSIONS.all { (it in x) == (it in y) }
    }

    /** Кириллицу на латиницу из каталога не меняем. */
    fun keepScript(mine: String, theirs: String): String {
        fun cyr(s: String) = s.any { it in '\u0400'..'\u04FF' }
        return if (cyr(mine) && !cyr(theirs)) mine else theirs
    }
}
