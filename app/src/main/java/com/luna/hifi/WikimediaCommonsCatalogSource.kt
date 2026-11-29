package com.luna.hifi

import android.text.Html
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Wikimedia Commons music/audio search. Results are admitted only if the file has
 * an explicit CC BY, CC BY-SA, CC0 or public-domain marker in extmetadata.
 */
class WikimediaCommonsCatalogSource : MusicCatalogSource {
    override val id = "wikimedia_commons"
    override val displayName = "Wikimedia Commons"

    override suspend fun search(query: String): List<OnlineTrack> {
        val terms = query.trim().take(100)
        if (terms.isBlank()) return emptyList()
        val searchExpression = "filetype:audio $terms"
        val endpoint = "https://commons.wikimedia.org/w/api.php?action=query&generator=search" +
            "&gsrsearch=${enc(searchExpression)}&gsrnamespace=6&gsrlimit=25" +
            "&prop=imageinfo&iiprop=url%7Cmime%7Csize%7Cextmetadata&format=json&formatversion=2"
        val root = JSONObject(commonsGet(endpoint))
        val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        val results = mutableListOf<OnlineTrack>()

        for (i in 0 until pages.length()) {
            val page = pages.optJSONObject(i) ?: continue
            val image = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val mime = image.optString("mime")
            val url = image.optString("url").takeIf { it.startsWith("https://") } ?: continue
            val extension = page.optString("title").substringAfterLast('.', "").lowercase()
            if (!mime.startsWith("audio/", ignoreCase = true) && !mime.equals("application/ogg", ignoreCase = true)) continue
            if (extension !in setOf("flac", "mp3", "ogg", "oga", "opus", "wav", "m4a", "aac")) continue

            val meta = image.optJSONObject("extmetadata") ?: continue
            // Commons returns extmetadata values as HTML; preserve the actual LicenseUrl href,
            // rather than the visible anchor text (for example, “CC BY-SA 4.0”).
            val licenseUrl = meta.licenseUrl() ?: continue
            if (!OpenLicensePolicy.permits(licenseUrl)) continue

            val author = meta.htmlText("Artist").ifBlank { meta.htmlText("Credit") }.ifBlank { "Автор не указан" }
            val title = page.optString("title").removePrefix("File:").substringBeforeLast('.')
            val size = image.optLong("size", 0L)
            val label = if (size > 0) "${size / (1024 * 1024)} MB" else "Wikimedia Commons"
            val format = extension.uppercase()
            results += OnlineTrack(
                id = page.optString("pageid").ifBlank { page.optString("title") },
                title = title.ifBlank { "Аудиофайл Commons" },
                artist = author,
                album = "Wikimedia Commons",
                durationSeconds = 0,
                streamUrl = url,
                downloadUrl = url,
                downloadAllowed = true,
                artworkUrl = null,
                licenseUrl = licenseUrl,
                source = displayName,
                sourceFormat = "$format · $label",
                fileExtension = extension,
                availableVariants = listOf(AudioVariant(format, url, extension, url)),
                attribution = author
            )
        }
        return results
    }
}

private fun JSONObject.htmlText(key: String): String {
    val value = optJSONObject(key)?.optString("value").orEmpty()
    return Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().trim()
}

private fun JSONObject.licenseUrl(): String? =
    OpenLicensePolicy.extractUrlFromMetadata(optJSONObject("LicenseUrl")?.optString("value"))


private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

private fun commonsGet(address: String): String {
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.connectTimeout = 12_000
    connection.readTimeout = 18_000
    connection.setRequestProperty("User-Agent", "LUNA-HiFi/1.2 (Android; open-audio discovery)")
    return try {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) error("Wikimedia HTTP $code: ${body.take(160)}")
        body
    } finally {
        connection.disconnect()
    }
}
