package com.luna.hifi

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.math.abs

data class LyricsResult(
    val trackName: String,
    val artistName: String,
    val plainLyrics: String?,
    val syncedLyrics: String?,
    val lines: List<LyricLine>
)

/**
 * LRCLIB client with an offline cache.
 *
 * The cache key is title + artist only. It used to include the duration in seconds, so a track
 * saved from a catalogue (duration 214 s) never matched the same file played from the device
 * (213 s), and lyrics fetched at download time were not found offline.
 */
class LyricsRepository(private val context: Context) {

    suspend fun find(track: String, artist: String, album: String?, durationMs: Long): LyricsResult? =
        withContext(Dispatchers.IO) {
            if (track.isBlank() || artist.isBlank()) return@withContext null
            cached(track, artist, CACHE)?.let { return@withContext it }

            // Старый кэш (без пословных таймингов) остаётся запасным, когда нет сети.
            val fresh = runCatching { fetch(track, artist, album, durationMs) }
                .getOrElse { cached(track, artist, OLD_CACHE) ?: throw it }
            fresh?.also { saveCache(track, artist, it) } ?: cached(track, artist, OLD_CACHE)
        }

    private fun fetch(track: String, artist: String, album: String?, durationMs: Long): LyricsResult? {
        val exact = exactMatch(track, artist, album, durationMs)
        if (exact != null && exact.hasWords()) return exact
        if (exact == null) return searchMatch(track, artist, durationMs)
        val other = runCatching { searchMatch(track, artist, durationMs) }.getOrNull()
        return if (other != null && other.hasWords()) other else exact
    }

    private fun LyricsResult.hasWords() = lines.any { it.words.isNotEmpty() }

    private fun exactMatch(track: String, artist: String, album: String?, durationMs: Long): LyricsResult? {
        val params = buildString {
            append("track_name=").append(enc(track))
            append("&artist_name=").append(enc(artist))
            if (!album.isNullOrBlank()) append("&album_name=").append(enc(album))
            if (durationMs > 0) append("&duration=").append(durationMs / 1000L)
        }
        val body = getJson("https://lrclib.net/api/get?$params") ?: return null
        return parse(JSONObject(body), track, artist)
    }

    /** Fallback when /api/get finds nothing: pick the closest-duration result that has lyrics. */
    private fun searchMatch(track: String, artist: String, durationMs: Long): LyricsResult? {
        val body = getJson("https://lrclib.net/api/search?track_name=${enc(track)}&artist_name=${enc(artist)}")
            ?: return null
        val array = JSONArray(body)
        var best: JSONObject? = null
        var bestScore = Long.MAX_VALUE
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optBoolean("instrumental", false)) continue
            val hasText = item.optString("syncedLyrics").let { it.isNotBlank() && it != "null" } ||
                item.optString("plainLyrics").let { it.isNotBlank() && it != "null" }
            if (!hasText) continue
            val itemMs = (item.optDouble("duration", 0.0) * 1000.0).toLong()
            val diff = if (durationMs > 0 && itemMs > 0) abs(itemMs - durationMs) else 0L
            // Пословная версия в пределах 2 с выигрывает у построчной.
            val score = diff + if (item.optBoolean("hasWordSync") && diff <= 2_000L) 0L else 10_000L
            // Reject obviously different versions (more than 5 s apart) when the duration is known.
            if (diff > 5_000L) continue
            if (score < bestScore) { best = item; bestScore = score }
        }
        return best?.let { parse(it, track, artist) }
    }

    private fun parse(json: JSONObject, track: String, artist: String): LyricsResult? {
        val words = json.optString("lyricsfile").takeIf { it.isNotBlank() && it != "null" }
            ?.let { LyricsFile.toEnhancedLrc(it) }
        val synced = words ?: json.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = json.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        if (synced == null && plain == null) return null
        return LyricsResult(
            trackName = json.optString("trackName", track),
            artistName = json.optString("artistName", artist),
            plainLyrics = plain,
            syncedLyrics = synced,
            lines = LrcParser.parse(synced.orEmpty())
        )
    }

    /** Returns the body, null for 404 / other non-success, and throws for rate limiting. */
    private fun getJson(address: String): String? {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        return try {
            when (val code = connection.responseCode) {
                429 -> error("LRCLIB временно ограничил запросы. Попробуй позже.")
                in 200..299 -> connection.inputStream.bufferedReader().use { it.readText() }
                else -> { if (code != 404) connection.errorStream?.close(); null }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun cacheFile(track: String, artist: String, dir: String): File {
        val key = "${track.trim().lowercase()}|${artist.trim().lowercase()}"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val directory = File(context.filesDir, dir).apply { mkdirs() }
        return File(directory, "$digest.json")
    }

    private fun cached(track: String, artist: String, dir: String): LyricsResult? = runCatching {
        val file = cacheFile(track, artist, dir)
        if (!file.exists()) return@runCatching null
        val json = JSONObject(file.readText())
        parse(json, track, artist)
    }.getOrNull()

    private fun saveCache(track: String, artist: String, result: LyricsResult) {
        runCatching {
            val json = JSONObject()
                .put("trackName", result.trackName)
                .put("artistName", result.artistName)
                .put("plainLyrics", result.plainLyrics ?: JSONObject.NULL)
                .put("syncedLyrics", result.syncedLyrics ?: JSONObject.NULL)
            cacheFile(track, artist, CACHE).writeText(json.toString())
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val USER_AGENT = "LUNA-HiFi/1.0.22 (https://github.com/Apap-git/luna)"
        const val CACHE = "lyrics2"
        const val OLD_CACHE = "lyrics"
    }
}
