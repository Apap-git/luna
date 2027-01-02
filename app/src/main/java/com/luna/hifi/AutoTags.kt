package com.luna.hifi

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Авто-слой названий и обложек. Файлы не меняются, ручное имя главнее.
 * s: ok = применено, ask = ждёт ответа, none = не найдено, skip = не нужно, off = откачено.
 */
object AutoTags {
    var version by mutableIntStateOf(0)
    @Volatile var current: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var queued = emptyList<String>()
    @Volatile private var lastTracks = emptyList<AudioTrack>()
    private var lastItunes = 0L

    private fun prefs(c: Context) = c.getSharedPreferences("auto_tags", Context.MODE_PRIVATE)
    private fun record(c: Context, key: String): JSONObject? =
        prefs(c).getString(key, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
    private fun put(c: Context, key: String, r: JSONObject) = prefs(c).edit().putString(key, r.toString()).apply()

    internal fun apply(c: Context, track: AudioTrack): AudioTrack {
        val r = record(c, track.uri.toString())
        val ok = r?.takeIf { it.optString("s") == "ok" }
        val cover = ok?.optString("c")?.takeIf { it.isNotEmpty() && File(it).exists() }
        return track.copy(
            title = TrackNames.title(c, track.uri) ?: ok?.optString("t")?.takeIf { it.isNotEmpty() } ?: track.title,
            artist = TrackNames.artist(c, track.uri) ?: ok?.optString("a")?.takeIf { it.isNotEmpty() } ?: track.artist,
            artworkUri = cover?.let { Uri.fromFile(File(it)) } ?: track.artworkUri
        )
    }

    internal fun start(c: Context, tracks: List<AudioTrack>) {
        lastTracks = tracks
        if (job?.isActive == true) return
        val app = c.applicationContext
        queued = tracks.map { it.uri.toString() }
        job = scope.launch {
            delay(2_000)
            val acoustIdReady = BuildConfig.ACOUSTID_API_KEY.isNotBlank() && AppPreferences(app).acoustIdUserKey.isNotBlank()
            val pending = tracks.filterTo(mutableListOf()) {
                val r = record(app, it.uri.toString())
                // When both AcoustID keys become available, retry tracks that were not fingerprinted yet.
                r == null || (acoustIdReady && !r.has("f") && r.optString("s") in listOf("none", "ask"))
            }
            var errors = 0
            var unseen = 0
            // Три ошибки сети подряд: выходим, продолжим при следующем запуске.
            while (pending.isNotEmpty() && errors < 3) {
                val track = pending.firstOrNull { it.uri.toString() == current } ?: pending.first()
                pending.remove(track)
                try {
                    if (process(app, track)) unseen++
                    errors = 0
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errors++
                }
                if (unseen >= 10 || (unseen > 0 && track.uri.toString() == current)) { version++; unseen = 0 }
            }
            if (unseen > 0) version++
        }
    }

    fun retry(c: Context) {
        val tracks = lastTracks
        job?.cancel()
        job = null
        start(c.applicationContext, tracks)
    }

    private suspend fun process(c: Context, track: AudioTrack): Boolean {
        val key = track.uri.toString()
        val messy = TrackNames.title(c, track.uri) == null && TrackMatch.isMessy(track.artist, track.title)
        if (!messy && hasCover(c, track.uri)) { put(c, key, JSONObject().put("s", "skip")); return false }
        val (artist, title) = TrackMatch.clean(track.artist, track.title)
        val found = search(artist, title, track.durationMs)
        val r = JSONObject().put("s", "none")
        val old = "${track.artist} — ${track.title}"
        if (found != null) {
            val (hit, match) = found
            if (messy) r.put("a", TrackMatch.keepScript(artist, hit.artist)).put("t", TrackMatch.keepScript(title, hit.title))
            if (match == Match.SURE) r.put("c", download(c, hit.coverUrl)).put("s", "ok")
            else if (messy) r.put("s", "ask").put("u", hit.coverUrl).put("o", old)
        } else if (messy && title != track.title) {
            r.put("s", "ask").put("a", artist).put("t", title).put("o", old)
        }
        val acoustIdUserKey = AppPreferences(c).acoustIdUserKey
        if (BuildConfig.ACOUSTID_API_KEY.isNotBlank() && acoustIdUserKey.isNotBlank()) {
            r.put("f", 1)
            // Sound recognition is the final fallback after catalogue matching, not only for garbled tags.
            val heard = if (found?.second != Match.SURE) recognize(c, track, acoustIdUserKey) else null
            if (heard != null) {
                r.put("a", TrackMatch.keepScript(artist, heard.first)).put("t", TrackMatch.keepScript(title, heard.second))
                if (TrackMatch.sameVersion(title, heard.second)) {
                    val url = search(heard.first, heard.second, track.durationMs)?.first?.coverUrl.orEmpty()
                    r.put("c", download(c, url)).put("s", "ok")
                } else {
                    r.put("s", "ask").put("o", old)
                }
            }
        }
        put(c, key, r)
        return r.getString("s") == "ok" || r.getString("s") == "ask"
    }

    /** AcoustID: (артист, название), только при уверенности от 0.9. */
    private fun recognize(c: Context, track: AudioTrack, userKey: String): Pair<String, String>? {
        val print = runCatching {
            decodeMono(c, track.uri)?.let { (pcm, rate) -> Chromaprint.raw(Chromaprint.resample(pcm, rate)) }
        }.getOrNull()
        if (print == null || print.isEmpty()) return null
        val fingerprint = URLEncoder.encode(Chromaprint.compress(print), "UTF-8")
        val address = "https://api.acoustid.org/v2/lookup?meta=recordings" +
            "&duration=${track.durationMs / 1000}&fingerprint=$fingerprint"
        // AcoustID recommends headers so keys do not end up in URL, proxy and server logs.
        val json = JSONObject(String(bytes(address, mapOf(
            "Acoustid-App-Key" to BuildConfig.ACOUSTID_API_KEY.trim(),
            "Acoustid-User-Key" to userKey.trim()
        ))))
        if (json.optString("status") != "ok") throw IOException("AcoustID")
        val results = json.getJSONArray("results")
        for (i in 0 until results.length()) {
            val result = results.getJSONObject(i)
            if (result.optDouble("score") < 0.9) continue
            val recordings = result.optJSONArray("recordings") ?: continue
            val best = (0 until recordings.length()).map { recordings.getJSONObject(it) }
                .filter { it.optString("title").isNotEmpty() && (it.optJSONArray("artists")?.length() ?: 0) > 0 }
                .minByOrNull { abs(it.optDouble("duration", 0.0) - track.durationMs / 1000.0) } ?: continue
            return best.getJSONArray("artists").getJSONObject(0).getString("name") to best.getString("title")
        }
        return null
    }

    private suspend fun search(artist: String, title: String, ms: Long): Pair<Candidate, Match>? {
        val q = URLEncoder.encode("$artist $title".trim(), "UTF-8")
        delay(250)
        val deezer = JSONObject(String(bytes("https://api.deezer.com/search?limit=10&q=$q")))
        if (deezer.has("error")) throw IOException("Deezer")
        val first = TrackMatch.best(artist, title, ms, candidates(deezer.getJSONArray("data")) {
            val album = it.getJSONObject("album")
            Candidate(it.getJSONObject("artist").getString("name"), it.getString("title"),
                album.optString("title"), it.getLong("duration") * 1000, album.optString("cover_xl"))
        })
        if (first?.second == Match.SURE) return first
        delay(lastItunes + 3_100 - System.currentTimeMillis())
        lastItunes = System.currentTimeMillis()
        val second = try {
            val json = JSONObject(String(bytes("https://itunes.apple.com/search?media=music&entity=song&limit=10&term=$q")))
            TrackMatch.best(artist, title, ms, candidates(json.getJSONArray("results")) {
                Candidate(it.getString("artistName"), it.getString("trackName"), it.optString("collectionName"),
                    it.optLong("trackTimeMillis"), it.optString("artworkUrl100").replace("100x100", "600x600"))
            })
        } catch (e: IOException) {
            if (first == null) throw e else null
        }
        return listOfNotNull(first, second).maxByOrNull { it.second }
    }

    private fun candidates(a: JSONArray, map: (JSONObject) -> Candidate): List<Candidate> =
        (0 until a.length()).mapNotNull { runCatching { map(a.getJSONObject(it)) }.getOrNull() }

    private fun bytes(address: String, headers: Map<String, String> = emptyMap()): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        try {
            if (connection.responseCode !in 200..299) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun download(c: Context, url: String): String {
        if (url.isEmpty()) return ""
        val file = File(File(c.filesDir, "covers").apply { mkdirs() }, "${url.hashCode()}.jpg")
        if (!file.exists()) {
            val temp = File(file.path + ".tmp")
            temp.writeBytes(bytes(url))
            temp.renameTo(file)
        }
        return file.absolutePath
    }

    private fun hasCover(c: Context, uri: Uri): Boolean {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(c, uri)
            reader.embeddedPicture != null
        } catch (_: Exception) {
            false
        } finally {
            reader.release()
        }
    }

    fun findCover(c: Context, uri: Uri, title: String, artist: String) {
        val app = c.applicationContext
        scope.launch {
            val message = try {
                val (a, t) = TrackMatch.clean(artist, title)
                val url = search(a, t, 0L)?.first?.coverUrl
                if (url.isNullOrEmpty()) "Обложка не нашлась" else {
                    val key = uri.toString()
                    val r = record(app, key)?.takeIf { it.optString("s") == "ok" } ?: JSONObject().put("s", "ok")
                    put(app, key, r.put("c", download(app, url)))
                    version++
                    "Обложка поставлена"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Нет связи с каталогом. Проверь сеть или VPN."
            }
            withContext(Dispatchers.Main) { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
        }
    }

    fun confirmed(c: Context, key: String) = record(c, key)?.optString("s") == "ok"
    fun coverFile(c: Context, key: String): File? =
        record(c, key)?.optString("c")?.takeIf { it.isNotEmpty() }?.let { File(it) }?.takeIf { it.exists() }

    fun canRevert(c: Context, uri: Uri) = record(c, uri.toString())?.optString("s") == "ok"

    fun revert(c: Context, key: String) {
        put(c, key, JSONObject().put("s", "off"))
        version++
    }

    fun revertAll(c: Context) {
        job?.cancel()
        (prefs(c).all.keys + queued).toSet().forEach { put(c, it, JSONObject().put("s", "off")) }
        version++
    }

    fun asks(c: Context): List<Pair<String, JSONObject>> = prefs(c).all.keys.mapNotNull { key ->
        record(c, key)?.takeIf { it.optString("s") == "ask" }?.let { key to it }
    }

    fun accept(c: Context, key: String) {
        val app = c.applicationContext
        scope.launch {
            val r = record(app, key) ?: return@launch
            runCatching { r.put("c", download(app, r.optString("u"))) }
            put(app, key, r.put("s", "ok"))
            version++
        }
    }
}

@Composable
fun AutoTagsBlock() {
    val context = LocalContext.current
    val preferences = remember { AppPreferences(context) }
    val asks = remember(AutoTags.version) { AutoTags.asks(context) }
    var userKey by remember { mutableStateOf(preferences.acoustIdUserKey) }
    var sure by remember { mutableStateOf(false) }
    Text("НАЗВАНИЯ И ОБЛОЖКИ", color = MutedText, fontSize = 10.sp, letterSpacing = 1.3.sp)
    Text(
        when {
            BuildConfig.ACOUSTID_API_KEY.isBlank() -> "Распознавание по звуку: отсутствует ключ приложения"
            userKey.isBlank() -> "Распознавание по звуку: добавь личный AcoustID User Key"
            else -> "Распознавание по звуку: оба ключа настроены"
        },
        color = MutedText,
        fontSize = 13.sp
    )
    OutlinedTextField(
        value = userKey,
        onValueChange = { userKey = it; preferences.acoustIdUserKey = it },
        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
        label = { Text("Личный AcoustID User API key") },
        supportingText = { Text("Ключ пользователя с acoustid.org. Сохраняется зашифрованным на этом телефоне.") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation()
    )
    TextButton(
        onClick = { AutoTags.retry(context) },
        enabled = BuildConfig.ACOUSTID_API_KEY.isNotBlank() && userKey.isNotBlank()
    ) { Text("Повторить поиск по звуку", color = Accent) }
    if (asks.isNotEmpty()) Text("Проверь сомнительные: ${asks.size}", color = MainText, fontSize = 13.sp)
    asks.take(20).forEach { (key, r) ->
        Text("${r.optString("o")}\n→ ${r.optString("a")} — ${r.optString("t")}", color = MainText, fontSize = 13.sp)
        Row {
            TextButton(onClick = { AutoTags.accept(context, key) }) { Text("Принять", color = Accent) }
            TextButton(onClick = { AutoTags.revert(context, key) }) { Text("Оставить как было", color = MutedText) }
        }
    }
    FileSyncButtons()
    TextButton(onClick = { if (sure) AutoTags.revertAll(context); sure = !sure }) {
        Text(if (sure) "Точно откатить всё?" else "Откатить всё", color = Accent)
    }
}
