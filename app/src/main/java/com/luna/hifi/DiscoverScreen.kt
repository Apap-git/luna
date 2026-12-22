package com.luna.hifi

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.app.DownloadManager
import android.os.Environment
import android.net.Uri
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

private val DiscoverBg: Color get() = LunaPalette.background
private val DiscoverPanel: Color get() = LunaPalette.panel
private val DiscoverAccent = LunaAccent
private val DiscoverMuted = Color(0xFF929BA8)

@Stable
class DiscoverScreenState {
    var query by mutableStateOf("")
    var tracks by mutableStateOf<List<OnlineTrack>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var artistProfile by mutableStateOf<JamendoArtistProfile?>(null)
    var artistLoading by mutableStateOf(false)
    var artistError by mutableStateOf<String?>(null)
    val listState = LazyListState()
}

@Composable
fun DiscoverScreen(
    context: android.content.Context,
    controller: MediaController?,
    state: DiscoverScreenState = remember { DiscoverScreenState() },
    onTrackStarted: () -> Unit
) {
    val preferences = remember { AppPreferences(context) }
    val clientId = preferences.jamendoClientId
    val quality = preferences.quality
    var variantTrack by remember { mutableStateOf<OnlineTrack?>(null) }
    var variantActionDownload by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var pendingDownload by remember { mutableStateOf<Pair<OnlineTrack, String>?>(null) }

    fun startDownloadNow(track: OnlineTrack, url: String) {
        runCatching { enqueueDownload(context, track, url) }
            .onSuccess {
                state.error = "Скачивание запущено: ${track.artist} — ${track.title} (${track.fileExtension.uppercase()}). Папка: Music/LUNA."
                // Fetch lyrics right away so they are cached and available offline with the file.
                scope.launch { runCatching { LyricsRepository(context).find(track.title, track.artist, track.album.ifBlank { null }, track.durationSeconds * 1000L) } }
            }
            .onFailure { state.error = "Не удалось начать скачивание: ${it.message ?: "ошибка"}" }
    }

    // Android 8-9 needs the legacy storage permission for DownloadManager's public Music folder.
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = pendingDownload
        pendingDownload = null
        if (granted && pending != null) startDownloadNow(pending.first, pending.second)
        else if (!granted) state.error = "Без доступа к памяти на Android 8–9 скачать трек нельзя."
    }

    fun startDownload(track: OnlineTrack, url: String) {
        val needsLegacyPermission = Build.VERSION.SDK_INT <= 28 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsLegacyPermission) {
            pendingDownload = track to url
            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            startDownloadNow(track, url)
        }
    }

    fun handleTrackAction(track: OnlineTrack, download: Boolean) {
        val variants = track.availableVariants.ifEmpty {
            listOf(AudioVariant(track.sourceFormat, track.streamUrl, track.fileExtension, track.downloadUrl))
        }
        val ask = download || (quality == AppPreferences.Quality.ASK_EACH_TIME && variants.size > 1)
        if (ask) {
            variantTrack = track
            variantActionDownload = download
        } else {
            val chosenVariant = preferredVariant(variants, quality)
            val chosen = track.copy(
                streamUrl = chosenVariant.url,
                downloadUrl = chosenVariant.downloadUrl,
                downloadAllowed = chosenVariant.downloadUrl != null,
                sourceFormat = chosenVariant.format,
                fileExtension = chosenVariant.extension
            )
            if (download) {
                chosen.downloadUrl?.let { url -> startDownload(chosen, url) }
            } else {
                controller?.setMediaItem(chosen.toMediaItem())
                controller?.prepare()
                controller?.play()
                onTrackStarted()
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Text("DISCOVER", color = DiscoverMuted, fontSize = 10.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(8.dp))
        Text("Найди новую музыку", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        Text("Открытые каталоги: Jamendo, Audius, ccMixter, Internet Archive и Wikimedia Commons. Дубликаты автоматически объединяются.", color = DiscoverMuted, fontSize = 11.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.query,
                onValueChange = { state.query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Исполнитель или песня") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = DiscoverAccent, cursorColor = DiscoverAccent)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = state.query.isNotBlank() && !state.loading,
                onClick = {
                    scope.launch {
                        state.loading = true
                        state.error = null
                        state.artistProfile = null
                        try {
                            val searchResult = withContext(Dispatchers.IO) {
                                val tasks = coroutineScope {
                                    val jobs = mutableListOf<Deferred<Pair<List<OnlineTrack>, String?>>>()
                                    if (preferences.includeJamendo) {
                                        if (clientId.isBlank()) {
                                            jobs += async { emptyList<OnlineTrack>() to "Jamendo: добавь client_id в настройках" }
                                        } else {
                                            jobs += async(Dispatchers.IO) {
                                                runCatching { JamendoCatalogSource(clientId.trim()).search(state.query.trim()) }
                                                    .fold({ it to null }, { emptyList<OnlineTrack>() to "Jamendo: ${it.message ?: "ошибка запроса"}" })
                                            }
                                        }
                                    }
                                    if (preferences.includeInternetArchive) {
                                        jobs += async(Dispatchers.IO) {
                                            runCatching { InternetArchiveCatalogSource().search(state.query.trim()) }
                                                .fold({ it to null }, { emptyList<OnlineTrack>() to "Internet Archive: ${it.message ?: "ошибка запроса"}" })
                                        }
                                    }
                                    if (preferences.includeAudius) {
                                        jobs += async(Dispatchers.IO) {
                                            runCatching { AudiusCatalogSource().search(state.query.trim()) }
                                                .fold({ it to null }, { emptyList<OnlineTrack>() to "Audius: ${it.message ?: "ошибка запроса"}" })
                                        }
                                    }
                                    if (preferences.includeCcMixter) {
                                        jobs += async(Dispatchers.IO) {
                                            runCatching { CcMixterCatalogSource().search(state.query.trim()) }
                                                .fold({ it to null }, { emptyList<OnlineTrack>() to "ccMixter: ${it.message ?: "ошибка запроса"}" })
                                        }
                                    }
                                    if (preferences.includeWikimedia) {
                                        jobs += async(Dispatchers.IO) {
                                            runCatching { WikimediaCommonsCatalogSource().search(state.query.trim()) }
                                                .fold({ it to null }, { emptyList<OnlineTrack>() to "Wikimedia: ${it.message ?: "ошибка запроса"}" })
                                        }
                                    }
                                    jobs.awaitAll()
                                }
                                deduplicateOnlineTracks(tasks.flatMap { it.first }) to tasks.mapNotNull { it.second }
                            }
                            state.tracks = searchResult.first
                            if (state.tracks.isEmpty()) state.error = (searchResult.second.takeIf { it.isNotEmpty() }?.joinToString(" · ")
                                ?: "Ничего не найдено. Проверь запрос или попробуй позже.")
                            else if (searchResult.second.isNotEmpty()) state.error = "Часть источников недоступна: ${searchResult.second.joinToString(" · ")}"
                        } catch (e: Exception) {
                            state.error = e.message ?: "Не удалось загрузить каталог."
                        } finally { state.loading = false }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = DiscoverAccent, contentColor = DiscoverBg),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
            ) { Icon(Icons.Default.Search, contentDescription = "Искать") }
        }
        Spacer(Modifier.height(12.dp))
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = DiscoverAccent)
        state.error?.let { Text(it, color = DiscoverMuted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp)) }
        if (state.artistLoading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = DiscoverAccent)
        state.artistError?.let { Text(it, color = DiscoverMuted, fontSize = 11.sp) }
        state.artistProfile?.let { profile ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DiscoverPanel).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(model = profile.imageUrl, contentDescription = null, modifier = Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${profile.albums.size} релизов · ${profile.tracks.size} треков", color = DiscoverMuted, fontSize = 11.sp)
                    if (profile.tags.isNotEmpty()) Text(profile.tags.take(5).joinToString(" · "), color = DiscoverAccent, fontSize = 10.sp)
                }
            }
            profile.description?.takeIf { it.isNotBlank() }?.let { Text(it.take(500), color = DiscoverMuted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 6.dp)) }
            if (profile.albums.isNotEmpty()) Text("АЛЬБОМЫ", color = DiscoverMuted, fontSize = 10.sp, letterSpacing = 1.4.sp)
            profile.albums.take(8).forEach { album ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    AsyncImage(model = album.imageUrl, contentDescription = null, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)))
                    Spacer(Modifier.width(8.dp))
                    Text(album.name, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    album.releaseDate?.let { Text(it.take(4), color = DiscoverMuted, fontSize = 10.sp) }
                }
            }
            Text("ТРЕКИ ИСПОЛНИТЕЛЯ", color = DiscoverMuted, fontSize = 10.sp, letterSpacing = 1.4.sp)
        }
        val visibleTracks = state.artistProfile?.tracks ?: state.tracks
        LazyColumn(state = state.listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(visibleTracks, key = { "${it.source}:${it.id}" }) { track ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DiscoverPanel).clickable {
                        handleTrackAction(track, false)
                    }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(model = track.artworkUrl, contentDescription = null, modifier = Modifier.size(58.dp).clip(RoundedCornerShape(9.dp)))
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            track.artist,
                            color = DiscoverMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (track.artistId != null && clientId.isNotBlank()) Modifier.clickable {
                                scope.launch {
                                    state.artistLoading = true
                                    state.artistError = null
                                    try {
                                        state.artistProfile = withContext(Dispatchers.IO) { JamendoArtistRepository(clientId.trim()).load(track.artistId) }
                                    } catch (e: Exception) { state.artistError = e.message ?: "Профиль недоступен." }
                                    finally { state.artistLoading = false }
                                }
                            } else Modifier
                        )
                        Text("${track.source} · ${track.sourceFormat}", color = DiscoverMuted, fontSize = 10.sp)
                        if (track.downloadAllowed) Text("Скачивание разрешено источником", color = DiscoverAccent, fontSize = 10.sp)
                    }
                    if (track.availableVariants.any { it.downloadUrl != null } || (track.availableVariants.isEmpty() && track.downloadUrl != null)) {
                        IconButton(onClick = { handleTrackAction(track, true) }) {
                            Icon(Icons.Default.Download, contentDescription = "Скачать", tint = DiscoverAccent)
                        }
                    }
                    IconButton(onClick = { handleTrackAction(track, false) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Слушать", tint = DiscoverAccent)
                    }
                }
            }
        }
    }

    variantTrack?.let { selectedTrack ->
        val variants = selectedTrack.availableVariants.ifEmpty {
            listOf(AudioVariant(selectedTrack.sourceFormat, selectedTrack.streamUrl, selectedTrack.fileExtension, selectedTrack.downloadUrl))
        }
        AlertDialog(
            onDismissRequest = { variantTrack = null },
            title = { Text(if (variantActionDownload) "Выбери формат загрузки" else "Выбери качество воспроизведения") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    variants.forEach { variant ->
                        TextButton(
                            enabled = !variantActionDownload || variant.downloadUrl != null,
                            onClick = {
                                val chosen = selectedTrack.copy(
                                    streamUrl = variant.url,
                                    downloadUrl = variant.downloadUrl,
                                    downloadAllowed = selectedTrack.downloadAllowed && variant.downloadUrl != null,
                                    sourceFormat = variant.format,
                                    fileExtension = variant.extension
                                )
                                if (variantActionDownload && chosen.downloadAllowed && chosen.downloadUrl != null) {
                                    startDownload(chosen, chosen.downloadUrl!!)
                                } else if (!variantActionDownload) {
                                    controller?.setMediaItem(chosen.toMediaItem())
                                    controller?.prepare()
                                    controller?.play()
                                    onTrackStarted()
                                }
                                variantTrack = null
                            }
                        ) { Text("${variant.format} · ${variant.extension}") }
                    }
                    if (variantActionDownload && !selectedTrack.downloadAllowed) {
                        Text("Источник не разрешает скачивание этого трека.", color = DiscoverMuted)
                    }
                    selectedTrack.attribution?.let { Text("Автор / указание авторства: $it", color = DiscoverMuted, fontSize = 10.sp) }
                    selectedTrack.licenseUrl?.let { Text("Лицензия: $it", color = DiscoverMuted, fontSize = 10.sp) }
                }
            },
            confirmButton = { TextButton(onClick = { variantTrack = null }) { Text("Закрыть") } },
            containerColor = DiscoverPanel,
            titleContentColor = Color.White,
            textContentColor = Color.White
        )
    }
}

private fun preferredVariant(variants: List<AudioVariant>, quality: AppPreferences.Quality): AudioVariant {
    if (variants.isEmpty()) error("У источника нет доступного формата")
    val rank = mapOf("flac" to 0, "wav" to 1, "alac" to 1, "ogg" to 2, "opus" to 2, "m4a" to 3, "mp3" to 4)
    if (quality == AppPreferences.Quality.FLAC_WHEN_AVAILABLE) {
        return variants.firstOrNull { it.extension.equals("flac", true) }
            ?: variants.minByOrNull { rank[it.extension.lowercase()] ?: 5 }
            ?: variants.first()
    }
    return variants.minByOrNull { rank[it.extension.lowercase()] ?: 5 } ?: variants.first()
}

private fun enqueueDownload(context: android.content.Context, track: OnlineTrack, url: String) {
    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle(track.title)
        .setDescription("Загрузка из ${track.source} · ${track.artist} · ${track.sourceFormat}")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(
            Environment.DIRECTORY_MUSIC,
            "LUNA/${safeFileName(track.artist)} - ${safeFileName(track.title)}.${track.fileExtension}"
        )
    (context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
}

private fun safeFileName(value: String): String = value.replace(Regex("""[\\/:*?"<>|]"""), "_").take(80)
