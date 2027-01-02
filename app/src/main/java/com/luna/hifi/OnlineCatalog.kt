package com.luna.hifi

import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Common contract so more legal/free catalogues can be added without changing the UI. */
interface MusicCatalogSource {
    val id: String
    val displayName: String
    suspend fun search(query: String): List<OnlineTrack>
}

data class AudioVariant(val format: String, val url: String, val extension: String, val downloadUrl: String? = null)

data class OnlineTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Int,
    val streamUrl: String,
    val downloadUrl: String?,
    val downloadAllowed: Boolean,
    val artworkUrl: String?,
    val licenseUrl: String?,
    val source: String,
    val sourceFormat: String = "Источник определяет формат",
    val fileExtension: String = "mp3",
    val availableVariants: List<AudioVariant> = emptyList(),
    val artistId: String? = null,
    val attribution: String? = null
)

/** Jamendo format variants are requested separately and merged by track ID. */
class JamendoCatalogSource(
    private val clientId: String
) : MusicCatalogSource {
    override val id = "jamendo"
    override val displayName = "Jamendo"

    override suspend fun search(query: String): List<OnlineTrack> {
        require(clientId.isNotBlank()) { "Добавь Jamendo client_id в настройках LUNA." }
        // Fetch every supported variant. The quality policy controls selection in the UI,
        // not which fallback formats are allowed to exist in the catalogue.
        val requestedFormats = listOf("flac", "ogg", "mp32")
        val byId = linkedMapOf<String, OnlineTrack>()
        val failures = mutableListOf<String>()
        val responses = coroutineScope {
            requestedFormats.map { format ->
                async(Dispatchers.IO) { format to runCatching { fetchFormat(query, format) } }
            }.awaitAll()
        }
        for ((_, result) in responses) {
            result.exceptionOrNull()?.let { failures += it.message ?: "ошибка API" }
            for (incoming in result.getOrDefault(emptyList())) {
                val previous = byId[incoming.id]
                val variant = incoming.availableVariants.firstOrNull() ?: continue
                if (previous == null) {
                    byId[incoming.id] = incoming
                } else {
                    val variants = (previous.availableVariants + variant).distinctBy { it.extension }
                    byId[incoming.id] = previous.copy(availableVariants = variants)
                }
            }
        }
        if (byId.isEmpty() && failures.isNotEmpty()) {
            throw IllegalStateException(failures.distinct().first())
        }
        return byId.values.map { track ->
            val sorted = track.availableVariants.sortedBy { qualityRank(it.extension) }
            val preferred = sorted.firstOrNull()
            if (preferred == null) track else track.copy(
                streamUrl = preferred.url,
                downloadUrl = preferred.downloadUrl,
                downloadAllowed = sorted.any { it.downloadUrl != null },
                sourceFormat = preferred.format,
                fileExtension = preferred.extension,
                availableVariants = sorted
            )
        }
    }

    private fun fetchFormat(query: String, format: String): List<OnlineTrack> {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val encodedClient = URLEncoder.encode(clientId, "UTF-8")
        val endpoint = "https://api.jamendo.com/v3.0/tracks/?client_id=$encodedClient&format=json" +
            "&limit=30&search=$encodedQuery&audioformat=$format&audiodlformat=$format&include=licenses" +
            "&track_type=single+albumtrack"
        val root = JSONObject(httpGet(endpoint))
        val results = root.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val audio = item.optString("audio").takeIf { it.startsWith("https://", ignoreCase = true) } ?: continue
                val allowed = item.optBoolean("audiodownload_allowed", false)
                val download = item.optString("audiodownload").takeIf { allowed && it.startsWith("https://", ignoreCase = true) }
                val extension = when (format) { "mp32" -> "mp3"; else -> format }
                add(OnlineTrack(
                    id = item.optString("id"),
                    title = item.optString("name", "Без названия"),
                    artist = item.optString("artist_name", "Неизвестный исполнитель"),
                    album = item.optString("album_name", ""),
                    durationSeconds = item.optInt("duration", 0),
                    streamUrl = audio,
                    downloadUrl = download,
                    downloadAllowed = allowed && download != null,
                    artworkUrl = item.optString("image").takeIf { it.startsWith("https://", ignoreCase = true) },
                    licenseUrl = item.optString("license_ccurl").takeIf { it.startsWith("https://", ignoreCase = true) },
                    source = displayName,
                    sourceFormat = format.uppercase(),
                    fileExtension = extension,
                    availableVariants = listOf(AudioVariant(format.uppercase(), audio, extension, download)),
                    artistId = item.optString("artist_id").takeIf { it.isNotBlank() },
                    attribution = item.optString("artist_name").takeIf { it.isNotBlank() }
                ))
            }
        }
    }

    private fun qualityRank(extension: String): Int = when (extension.lowercase()) {
        "flac" -> 0
        "ogg", "opus" -> 1
        "wav" -> 2
        "mp3" -> 3
        else -> 4
    }
}


data class JamendoAlbum(val id: String, val name: String, val imageUrl: String?, val releaseDate: String?)

data class JamendoArtistProfile(
    val id: String,
    val name: String,
    val imageUrl: String?,
    val website: String?,
    val description: String?,
    val tags: List<String>,
    val albums: List<JamendoAlbum>,
    val tracks: List<OnlineTrack>
)

class JamendoArtistRepository(
    private val clientId: String
) {
    suspend fun load(artistId: String): JamendoArtistProfile {
        require(clientId.isNotBlank()) { "Для профилей Jamendo нужен client_id." }
        val client = "client_id=${URLEncoder.encode(clientId, "UTF-8")}&format=json&"
        val artistRoot = JSONObject(httpGet("https://api.jamendo.com/v3.0/artists/?${client}id=${URLEncoder.encode(artistId, "UTF-8")}"))
        val artist = artistRoot.optJSONArray("results")?.optJSONObject(0) ?: error("Профиль исполнителя не найден.")
        val infoRoot = JSONObject(httpGet("https://api.jamendo.com/v3.0/artists/musicinfo/?${client}id=${URLEncoder.encode(artistId, "UTF-8")}"))
        val info = infoRoot.optJSONArray("results")?.optJSONObject(0)
        val tagsArray = info?.optJSONArray("tags")
        val tags = buildList<String> {
            if (tagsArray != null) for (i in 0 until tagsArray.length()) {
                val tag = tagsArray.optJSONObject(i)?.optString("name").orEmpty()
                if (tag.isNotBlank()) add(tag)
            }
        }
        val albumsRoot = JSONObject(httpGet("https://api.jamendo.com/v3.0/artists/albums/?${client}id=${URLEncoder.encode(artistId, "UTF-8")}&limit=50"))
        val albumsArray = albumsRoot.optJSONArray("results")
        val albums = buildList<JamendoAlbum> {
            if (albumsArray != null) for (i in 0 until albumsArray.length()) {
                val album = albumsArray.optJSONObject(i) ?: continue
                add(JamendoAlbum(album.optString("id"), album.optString("name"), album.optString("image").takeIf { it.startsWith("https://", ignoreCase = true) }, album.optString("releasedate").takeIf { it.isNotBlank() }))
            }
        }
        // Fetch every supported variant. The quality policy controls selection in the UI,
        // not which fallback formats are allowed to exist in the catalogue.
        val requestedFormats = listOf("flac", "ogg", "mp32")
        val tracksById = linkedMapOf<String, OnlineTrack>()
        val trackResponses = coroutineScope {
            requestedFormats.map { format ->
                async(Dispatchers.IO) {
                    format to runCatching {
                        JSONObject(httpGet("https://api.jamendo.com/v3.0/artists/tracks/?${client}id=${URLEncoder.encode(artistId, "UTF-8")}&limit=50&audioformat=$format&audiodlformat=$format&track_type=single+albumtrack"))
                            .optJSONArray("results")
                    }
                }
            }.awaitAll()
        }
        for ((format, response) in trackResponses) {
            val trackArray = response.getOrNull() ?: continue
            for (i in 0 until trackArray.length()) {
                val item = trackArray.optJSONObject(i) ?: continue
                val audio = item.optString("audio").takeIf { it.startsWith("https://", ignoreCase = true) } ?: continue
                val allowed = item.optBoolean("audiodownload_allowed", false)
                val download = item.optString("audiodownload").takeIf { allowed && it.startsWith("https://", ignoreCase = true) }
                val extension = if (format == "mp32") "mp3" else format
                val variant = AudioVariant(format.uppercase(), audio, extension, download)
                val incoming = OnlineTrack(
                    id = item.optString("id"), title = item.optString("name"),
                    artist = item.optString("artist_name", artist.optString("name")),
                    album = item.optString("album_name"), durationSeconds = item.optInt("duration"),
                    streamUrl = audio,
                    downloadUrl = download,
                    downloadAllowed = download != null,
                    artworkUrl = item.optString("image").takeIf { it.startsWith("https://", ignoreCase = true) },
                    licenseUrl = item.optString("license_ccurl").takeIf { it.startsWith("https://", ignoreCase = true) },
                    source = "Jamendo", sourceFormat = format.uppercase(), fileExtension = extension,
                    availableVariants = listOf(variant), artistId = artistId,
                    attribution = item.optString("artist_name").takeIf { it.isNotBlank() }
                )
                val previous = tracksById[incoming.id]
                tracksById[incoming.id] = if (previous == null) incoming else previous.copy(
                    availableVariants = (previous.availableVariants + variant).distinctBy { it.extension }
                )
            }
        }
        val tracks = tracksById.values.map { track ->
            val sorted = track.availableVariants.sortedBy { variant ->
                when (variant.extension.lowercase()) { "flac" -> 0; "ogg", "opus" -> 1; "mp3" -> 2; else -> 3 }
            }
            val preferred = sorted.firstOrNull()
            if (preferred == null) track else track.copy(
                streamUrl = preferred.url,
                downloadUrl = preferred.downloadUrl,
                downloadAllowed = sorted.any { it.downloadUrl != null },
                sourceFormat = preferred.format,
                fileExtension = preferred.extension,
                availableVariants = sorted
            )
        }

        return JamendoArtistProfile(
            id = artistId,
            name = artist.optString("name", "Unknown artist"),
            imageUrl = artist.optString("image").takeIf { it.startsWith("https://", ignoreCase = true) },
            website = artist.optString("website").takeIf { it.startsWith("https://", ignoreCase = true) },
            description = info?.optString("description")?.takeIf { it.isNotBlank() && it != "null" }?.replace(Regex("<[^>]*>"), " "),
            tags = tags,
            albums = albums,
            tracks = tracks
        )
    }
}

private fun httpGet(address: String): String {
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.requestMethod = "GET"
    connection.connectTimeout = 12_000
    connection.readTimeout = 18_000
    connection.setRequestProperty("User-Agent", "LUNA-HiFi/1.1 (Android music app)")
    return try {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) error("HTTP $code: ${body.take(180)}")
        body
    } finally {
        connection.disconnect()
    }
}

fun OnlineTrack.toMediaItem(): androidx.media3.common.MediaItem {
    val metadata = androidx.media3.common.MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .apply { artworkUrl?.let { setArtworkUri(Uri.parse(it)) } }
        .build()
    return androidx.media3.common.MediaItem.Builder()
        .setMediaId("online:$source:$id")
        .setUri(streamUrl)
        .setMediaMetadata(metadata)
        .build()
}

private fun escapeArchiveQuery(query: String): String = query.trim().take(100)
    .replace(Regex("""([+\-!(){}\[\]^\"~*?:\\/])"""), """\\$1""")

/** Archive metadata fields are sometimes a string and sometimes an array; flatten either to text. */
private fun JSONObject.flatText(key: String): String = when (val value = opt(key)) {
    null, JSONObject.NULL -> ""
    is org.json.JSONArray -> (0 until value.length())
        .map { value.optString(it) }
        .filter { it.isNotBlank() }
        .joinToString(", ")
    else -> value.toString()
}

/** Internet Archive adapter restricted to explicitly allowed CC BY / BY-SA / CC0 / Public Domain metadata. */
class InternetArchiveCatalogSource : MusicCatalogSource {
    override val id = "internet_archive"
    override val displayName = "Internet Archive"

    override suspend fun search(query: String): List<OnlineTrack> {
        val safeQuery = escapeArchiveQuery(query)
        if (safeQuery.isBlank()) return emptyList()
        val q = "mediatype:audio AND (licenseurl:http*creativecommons.org* OR licenseurl:http*publicdomain*) AND (title:\"$safeQuery\" OR creator:\"$safeQuery\")"
        val endpoint = "https://archive.org/advancedsearch.php?q=${URLEncoder.encode(q, "UTF-8")}" +
            "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&rows=12&page=1&output=json"
        val response = JSONObject(httpGet(endpoint)).optJSONObject("response") ?: return emptyList()
        val docs = response.optJSONArray("docs") ?: return emptyList()

        // Each item needs its own metadata request. Running them one after another could take
        // minutes on a slow link, so fetch up to four at once and keep the original order.
        val gate = Semaphore(4)
        return coroutineScope {
            (0 until docs.length()).map { index ->
                async(Dispatchers.IO) {
                    val doc = docs.optJSONObject(index) ?: return@async null
                    gate.withPermit { runCatching { buildTrack(doc) }.getOrNull() }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun buildTrack(doc: JSONObject): OnlineTrack? {
        val identifier = doc.optString("identifier")
        if (identifier.isBlank()) return null
        val metadata = JSONObject(httpGet("https://archive.org/metadata/${Uri.encode(identifier)}"))
        val meta = metadata.optJSONObject("metadata") ?: return null
        val license = meta.optString("licenseurl").ifBlank { doc.optString("licenseurl") }
        if (!OpenLicensePolicy.permits(license)) return null
        val files = metadata.optJSONArray("files") ?: return null
        val variants = mutableListOf<AudioVariant>()
        for (j in 0 until files.length()) {
            val file = files.optJSONObject(j) ?: continue
            val name = file.optString("name")
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in setOf("flac", "mp3", "ogg", "m4a", "wav")) continue
            val source = file.optString("source")
            if (source == "original" || source.isBlank()) {
                // Keep "/" so files inside sub-folders still resolve; Uri.encode already escapes spaces.
                val directUrl = "https://archive.org/download/${Uri.encode(identifier)}/${Uri.encode(name, "/")}"
                variants += AudioVariant(ext.uppercase(), directUrl, ext, directUrl)
            }
        }
        val distinctVariants = variants.distinctBy { it.extension }.sortedBy { if (it.extension == "flac") 0 else 1 }
        val preferred = distinctVariants.firstOrNull() ?: return null
        val creator = meta.flatText("creator").ifBlank { doc.flatText("creator") }
            .ifBlank { "Internet Archive contributor" }
        return OnlineTrack(
            id = identifier,
            title = meta.flatText("title").ifBlank { doc.flatText("title") }.ifBlank { identifier },
            artist = creator,
            album = meta.flatText("collection").ifBlank { "Internet Archive" },
            durationSeconds = 0,
            streamUrl = preferred.url,
            downloadUrl = preferred.url,
            downloadAllowed = true,
            artworkUrl = "https://archive.org/services/img/${Uri.encode(identifier)}",
            licenseUrl = license,
            source = displayName,
            sourceFormat = preferred.extension.uppercase(),
            fileExtension = preferred.extension,
            availableVariants = distinctVariants,
            attribution = creator
        )
    }
}


/** Audius public discovery API (no API key required). */
class AudiusCatalogSource : MusicCatalogSource {
    override val id = "audius"
    override val displayName = "Audius"

    private fun resolveHost(): String {
        return runCatching {
            val data = JSONObject(httpGet("https://api.audius.co")).optJSONArray("data")
            val first = data?.optString(0).orEmpty()
            if (first.startsWith("https://", ignoreCase = true)) first.trimEnd('/')
            else "https://discoveryprovider.audius.co"
        }.getOrDefault("https://discoveryprovider.audius.co")
    }

    override suspend fun search(query: String): List<OnlineTrack> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val host = resolveHost()
        val endpoint = "$host/v1/tracks/search?query=${URLEncoder.encode(clean, "UTF-8")}&app_name=LUNA-HiFi"
        val data = JSONObject(httpGet(endpoint)).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                if (!item.optBoolean("is_streamable", true) || item.optBoolean("is_stream_gated", false)) continue
                val user = item.optJSONObject("user")
                val artist = user?.optString("name")?.takeIf { it.isNotBlank() } ?: "Audius artist"
                val title = item.optString("title").takeIf { it.isNotBlank() } ?: continue
                val artworkObj = item.optJSONObject("artwork")
                val artwork = artworkObj?.optString("480x480")?.takeIf { it.startsWith("https://", true) }
                    ?: artworkObj?.optString("150x150")?.takeIf { it.startsWith("https://", true) }
                val streamUrl = "$host/v1/tracks/${Uri.encode(id)}/stream?app_name=LUNA-HiFi"
                val downloadable = item.optBoolean("is_downloadable", false) || item.optBoolean("downloadable", false)
                val downloadUrl = if (downloadable) "$host/v1/tracks/${Uri.encode(id)}/download?app_name=LUNA-HiFi" else null
                add(OnlineTrack(
                    id = id,
                    title = title,
                    artist = artist,
                    album = "Audius",
                    durationSeconds = item.optInt("duration", 0),
                    streamUrl = streamUrl,
                    downloadUrl = downloadUrl,
                    downloadAllowed = downloadable,
                    artworkUrl = artwork,
                    licenseUrl = null,
                    source = displayName,
                    sourceFormat = "MP3",
                    fileExtension = "mp3",
                    availableVariants = listOf(AudioVariant("MP3", streamUrl, "mp3", downloadUrl)),
                    attribution = artist
                ))
            }
        }
    }
}

/** ccMixter public JSON query API (Creative Commons remixes and originals, no key required). */
class CcMixterCatalogSource : MusicCatalogSource {
    override val id = "ccmixter"
    override val displayName = "ccMixter"

    override suspend fun search(query: String): List<OnlineTrack> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val endpoint = "https://ccmixter.org/api/query?format=json&limit=20&search=${URLEncoder.encode(clean, "UTF-8")}"
        val array = org.json.JSONArray(httpGet(endpoint))
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optString("upload_id").takeIf { it.isNotBlank() } ?: continue
                val title = item.optString("upload_name").takeIf { it.isNotBlank() } ?: continue
                val artist = item.optString("user_real_name").takeIf { it.isNotBlank() }
                    ?: item.optString("user_name").takeIf { it.isNotBlank() }
                    ?: "ccMixter artist"
                val license = item.optString("license_url").takeIf { it.startsWith("http", ignoreCase = true) }
                val files = item.optJSONArray("files") ?: continue
                val variants = mutableListOf<AudioVariant>()
                for (f in 0 until files.length()) {
                    val file = files.optJSONObject(f) ?: continue
                    val rawUrl = file.optString("download_url")
                    val url = if (rawUrl.startsWith("http://", true)) "https://" + rawUrl.removePrefix("http://") else rawUrl
                    if (!url.startsWith("https://", true)) continue
                    val ext = file.optJSONObject("file_format_info")?.optString("default-ext")?.lowercase()
                        ?.ifBlank { file.optString("file_name").substringAfterLast('.', "").lowercase() }
                        .orEmpty()
                    if (ext !in setOf("flac", "mp3", "ogg", "wav", "m4a")) continue
                    variants += AudioVariant(ext.uppercase(), url, ext, url)
                }
                val distinct = variants.distinctBy { it.extension }.sortedBy { if (it.extension == "flac") 0 else 1 }
                val preferred = distinct.firstOrNull() ?: continue
                add(OnlineTrack(
                    id = id,
                    title = title,
                    artist = artist,
                    album = "ccMixter",
                    durationSeconds = 0,
                    streamUrl = preferred.url,
                    downloadUrl = preferred.downloadUrl,
                    downloadAllowed = true,
                    artworkUrl = null,
                    licenseUrl = license,
                    source = displayName,
                    sourceFormat = preferred.format,
                    fileExtension = preferred.extension,
                    availableVariants = distinct,
                    attribution = artist
                ))
            }
        }
    }
}

// Из скобок вырезаем только «шум» (official video, lyrics, feat. ...).
// Скобки с remix / live / acoustic / instrumental и т.п. остаются в ключе,
// иначе оригинал и ремикс одного трека склеились бы в один.
private val trackNoiseRegex = Regex(
    "\\s*[(\\[][^)\\]]*\\b(official|audio|video|lyrics?|visuali[sz]er|explicit|hd|hq|4k|feat|ft|prod)\\b[^)\\]]*[)\\]]",
    RegexOption.IGNORE_CASE
)
private val trackNonWordRegex = Regex("[^\\p{L}\\p{N}]+")

private fun normalizeTrackToken(value: String): String {
    return value.lowercase()
        .replace(trackNoiseRegex, " ")
        .replace(trackNonWordRegex, " ")
        .trim()
}

private fun trackDedupKey(track: OnlineTrack): String {
    val normTitle = normalizeTrackToken(track.title)
    val normArtist = normalizeTrackToken(track.artist)
    val genericArtist = normArtist.isBlank() || normArtist in setOf(
        "неизвестный исполнитель",
        "internet archive contributor",
        "wikimedia commons",
        "unknown artist",
        "unknown user",
        "unknown",
        "various artists"
    )
    return if (normTitle.isBlank() || genericArtist) {
        "${track.source}:${track.id}"
    } else {
        "$normArtist::$normTitle"
    }
}

private fun trackPriorityScore(track: OnlineTrack): Int {
    var score = 0
    if (track.downloadAllowed) score += 10
    if (track.availableVariants.any { it.extension.equals("flac", true) }) score += 5
    if (!track.artworkUrl.isNullOrBlank()) score += 2
    if (track.durationSeconds > 0) score += 1
    return score
}

/**
 * Deduplicates tracks across and within catalogs by normalized (artist, title),
 * keeping the richest entry and merging unique audio variants.
 */
fun deduplicateOnlineTracks(tracks: List<OnlineTrack>): List<OnlineTrack> {
    val exactDistinct = tracks.distinctBy { "${it.source}:${it.id}" }
    val merged = linkedMapOf<String, OnlineTrack>()
    for (track in exactDistinct) {
        val key = trackDedupKey(track)
        val existing = merged[key]
        if (existing == null) {
            merged[key] = track
        } else {
            val primary = if (trackPriorityScore(track) > trackPriorityScore(existing)) track else existing
            val secondary = if (primary === track) existing else track
            val combinedVariants = (primary.availableVariants + secondary.availableVariants)
                .distinctBy { "${it.extension.lowercase()}:${it.url}" }
            merged[key] = primary.copy(
                availableVariants = combinedVariants,
                downloadAllowed = primary.downloadAllowed || secondary.downloadAllowed,
                downloadUrl = primary.downloadUrl ?: secondary.downloadUrl,
                artworkUrl = primary.artworkUrl ?: secondary.artworkUrl
            )
        }
    }
    return merged.values.toList()
}
