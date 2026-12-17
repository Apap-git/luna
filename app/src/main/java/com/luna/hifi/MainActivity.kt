package com.luna.hifi

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

private val Background = Color(0xFF090B10)
private val Panel = Color(0xFF151A22)
private val PanelLight = Color(0xFF202733)
private val Accent = Color(0xFFC7F36B)
private val MainText = Color(0xFFF4F6F8)
private val MutedText = Color(0xFF929BA8)

private data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
    val artworkUri: Uri?
)

private data class PlayerSnapshot(
    val isPlaying: Boolean = false,
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val title: String = "Ничего не играет",
    val artist: String = "Выбери музыку из библиотеки",
    val album: String? = null,
    val artworkUri: Uri? = null,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasMedia: Boolean = false
)

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val controllerState = mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connectToPlaybackService()

        setContent {
            LunaTheme {
                LunaApp(
                    context = this,
                    controller = controllerState.value
                )
            }
        }
    }

    private fun connectToPlaybackService() {
        val token = SessionToken(this, ComponentName(this, MusicPlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    controllerState.value = future.get()
                } catch (_: Exception) {
                    controllerState.value = null
                }
            },
            ContextCompat.getMainExecutor(this)
        )
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }
}

@Composable
private fun LunaTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Accent,
        onPrimary = Background,
        secondary = Accent,
        background = Background,
        surface = Panel,
        onBackground = MainText,
        onSurface = MainText
    )
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
private fun LunaApp(context: Context, controller: MediaController?) {
    var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
    var tracks by remember { mutableStateOf(emptyList<AudioTrack>()) }
    var search by remember { mutableStateOf("") }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showDiscover by remember { mutableStateOf(false) }
    var showAudioLab by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf(PlayerSnapshot()) }
    var audioSessionId by remember { mutableIntStateOf(0) }
    var audioFormatInfo by remember { mutableStateOf(AudioFormatInfo.load(context)) }
    val libraryListState = rememberLazyListState()
    val discoverState = remember { DiscoverScreenState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    // Android 13+ hides the playback notification until this runtime permission is granted.
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    BackHandler(enabled = showNowPlaying || showDiscover || showAudioLab || showSettings) {
        if (showNowPlaying) {
            showNowPlaying = false
        } else {
            showDiscover = false
            showAudioLab = false
            showSettings = false
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            tracks = withContext(Dispatchers.IO) { queryAudioTracks(context) }
        }
    }

    LaunchedEffect(controller) {
        if (controller != null) {
            while (isActive) {
                snapshot = controller.toSnapshot()
                audioSessionId = context.getSharedPreferences("luna_audio", Context.MODE_PRIVATE)
                    .getInt("audio_session_id", 0)
                audioFormatInfo = AudioFormatInfo.load(context)
                delay(450)
            }
        } else {
            snapshot = PlayerSnapshot()
        }
    }

    val filteredTracks = remember(tracks, search) {
        if (search.isBlank()) tracks
        else tracks.filter {
            it.title.contains(search, ignoreCase = true) ||
                it.artist.contains(search, ignoreCase = true) ||
                it.album.contains(search, ignoreCase = true)
        }
    }

    val currentTrack = tracks.firstOrNull { it.uri.toString() == controller?.currentMediaItem?.mediaId }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Header()

            if (!showNowPlaying) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        "МУЗЫКА" to (!showDiscover && !showAudioLab && !showSettings),
                        "DISCOVER" to showDiscover,
                        "AUDIO LAB" to showAudioLab,
                        "SETTINGS" to showSettings
                    )
                    tabs.forEachIndexed { index, (label, selected) ->
                        Button(
                            onClick = {
                                showDiscover = index == 1
                                showAudioLab = index == 2
                                showSettings = index == 3
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) Accent else PanelLight,
                                contentColor = if (selected) Background else MainText
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text(label, fontSize = 9.sp, maxLines = 1) }
                    }
                }
            }

            // место под плавающую капсулу мини-плеера (чтобы низ экранов не прятался под ней)
            val miniPlayerSpace = if (snapshot.hasMedia) 84.dp else 0.dp

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (showNowPlaying) {
                    NowPlayingScreen(
                        snapshot = snapshot,
                        track = currentTrack,
                        controller = controller,
                        audioSessionId = audioSessionId,
                        context = context,
                        onBack = { showNowPlaying = false }
                    )
                } else if (showDiscover) {
                    Box(Modifier.fillMaxSize().padding(bottom = miniPlayerSpace)) {
                        DiscoverScreen(
                            context = context,
                            controller = controller,
                            state = discoverState,
                            onTrackStarted = { showNowPlaying = true }
                        )
                    }
                } else if (showAudioLab) {
                    Box(Modifier.fillMaxSize().padding(bottom = miniPlayerSpace)) {
                        if (AppPreferences(context).audioLabEnabled) {
                            AudioLabScreen(audioSessionId = audioSessionId, formatInfo = audioFormatInfo)
                        } else {
                            Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.Center) {
                                Text("Audio Lab выключен в настройках.", color = MainText)
                            }
                        }
                    }
                } else if (showSettings) {
                    Box(Modifier.fillMaxSize().padding(bottom = miniPlayerSpace)) {
                        SettingsScreen(context)
                    }
                } else if (!hasPermission) {
                    PermissionPanel(
                        onGrant = {
                            val permission = audioPermission()
                            permissionLauncher.launch(permission)
                        }
                    )
                } else {
                    LibraryScreen(
                        tracks = filteredTracks,
                        totalTracks = tracks.size,
                        search = search,
                        onSearchChange = { search = it },
                        listState = libraryListState,
                        bottomPadding = if (snapshot.hasMedia) 92.dp else 18.dp,
                        controllerReady = controller != null,
                        onTrackClick = { index ->
                            val queue = filteredTracks.map { it.toMediaItem() }
                            controller?.setMediaItems(queue, index, C.TIME_UNSET)
                            controller?.prepare()
                            controller?.play()
                            showNowPlaying = true
                        }
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = snapshot.hasMedia && !showNowPlaying,
                    enter = slideInVertically(
                        animationSpec = spring(
                            dampingRatio = 0.75f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    MiniPlayer(
                        snapshot = snapshot,
                        track = currentTrack,
                        controller = controller,
                        onOpen = { showNowPlaying = true }
                    )
                }
            }
        }
    }
}

private fun hasAudioPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        audioPermission()
    ) == PackageManager.PERMISSION_GRANTED
}

private fun audioPermission(): String = if (Build.VERSION.SDK_INT >= 33) {
    Manifest.permission.READ_MEDIA_AUDIO
} else {
    Manifest.permission.READ_EXTERNAL_STORAGE
}

private fun queryAudioTracks(context: Context): List<AudioTrack> {
    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.ALBUM_ID
    )
    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 15000"
    val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
    val result = mutableListOf<AudioTrack>()

    context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idColumn)
            val albumId = cursor.getLong(albumIdColumn)
            val contentUri = Uri.withAppendedPath(collection, id.toString())
            val artwork = if (albumId > 0) {
                Uri.parse("content://media/external/audio/albumart/$albumId")
            } else null

            result += AudioTrack(
                id = id,
                title = cursor.getString(titleColumn)?.takeIf { it.isNotBlank() } ?: "Без названия",
                artist = cursor.getString(artistColumn)?.takeIf { it.isNotBlank() } ?: "Неизвестный исполнитель",
                album = cursor.getString(albumColumn).orEmpty(),
                durationMs = cursor.getLong(durationColumn),
                uri = contentUri,
                artworkUri = artwork
            )
        }
    }

    return result
}

private fun AudioTrack.toMediaItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .apply { artworkUri?.let { setArtworkUri(it) } }
        .build()

    return MediaItem.Builder()
        .setMediaId(uri.toString())
        .setUri(uri)
        .setMediaMetadata(metadata)
        .build()
}

private fun MediaController.toSnapshot(): PlayerSnapshot {
    val item = currentMediaItem
    return PlayerSnapshot(
        isPlaying = isPlaying,
        currentIndex = currentMediaItemIndex,
        positionMs = currentPosition.coerceAtLeast(0L),
        durationMs = duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L,
        title = item?.mediaMetadata?.title?.toString() ?: "Ничего не играет",
        artist = item?.mediaMetadata?.artist?.toString() ?: "Выбери музыку из библиотеки",
        album = item?.mediaMetadata?.albumTitle?.toString(),
        artworkUri = item?.mediaMetadata?.artworkUri,
        shuffleEnabled = shuffleModeEnabled,
        repeatMode = repeatMode,
        hasMedia = mediaItemCount > 0
    )
}

@Composable
private fun Header() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Background)
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = Background,
                    modifier = Modifier.size(27.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("LUNA", color = MainText, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("HI-FI PLAYER", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp)
            }
        }
        Text("LOCAL + ONLINE", color = MutedText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
    }
}

@Composable
private fun PermissionPanel(onGrant: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = Accent, modifier = Modifier.size(58.dp))
        Spacer(Modifier.height(18.dp))
        Text("Твоя музыка ждёт", color = MainText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Разреши доступ к аудиофайлам, чтобы LUNA нашла музыку на телефоне.",
            color = MutedText,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onGrant,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)
        ) {
            Text("ОТКРЫТЬ БИБЛИОТЕКУ", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LibraryScreen(
    tracks: List<AudioTrack>,
    totalTracks: Int,
    search: String,
    onSearchChange: (String) -> Unit,
    listState: LazyListState,
    bottomPadding: androidx.compose.ui.unit.Dp,
    controllerReady: Boolean,
    onTrackClick: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text("ТВОЯ КОЛЛЕКЦИЯ", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Музыка", color = MainText, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                Text("$totalTracks треков", color = MutedText, fontSize = 12.sp, modifier = Modifier.padding(bottom = 5.dp))
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = search,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = MutedText) },
                placeholder = { Text("Название, альбом или исполнитель", color = MutedText, fontSize = 13.sp) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MainText,
                    unfocusedTextColor = MainText,
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = PanelLight,
                    cursorColor = Accent,
                    focusedContainerColor = Panel,
                    unfocusedContainerColor = Panel
                )
            )
            Spacer(Modifier.height(14.dp))
        }

        if (tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Музыка не найдена на устройстве", color = MutedText, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { if (controllerReady) onTrackClick(index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: AudioTrack, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(track.artworkUri, Modifier.size(52.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, color = MainText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(track.artist, color = MutedText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatTime(track.durationMs), color = MutedText, fontSize = 11.sp)
    }
}

@Composable
private fun AlbumArt(uri: Uri?, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF273447), Color(0xFF111820)))),
        contentAlignment = Alignment.Center
    ) {
        if (uri != null) {
            AsyncImage(
                model = uri,
                contentDescription = "Обложка альбома",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Accent, modifier = Modifier.size(25.dp))
        }
    }
}

@Composable
private fun MiniPlayer(
    snapshot: PlayerSnapshot,
    track: AudioTrack?,
    controller: MediaController?,
    onOpen: () -> Unit
) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(snapshot.isPlaying) {
        if (snapshot.isPlaying) {
            while (isActive) {
                val target = angle.value + 360f
                angle.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 12000, easing = LinearEasing)
                )
            }
        }
    }

    val targetProgress = if (snapshot.durationMs > 0) {
        (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animProgress by animateFloatAsState(targetValue = targetProgress, label = "miniProgress")
    val artUri = snapshot.artworkUri ?: track?.artworkUri

    Row(
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(Color(0xFF1A1F2B))
            .border(1.dp, PanelLight, RoundedCornerShape(32.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .rotate(angle.value)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF273447), Color(0xFF111820))))
                .border(2.dp, Accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (artUri != null) {
                AsyncImage(
                    model = artUri,
                    contentDescription = "Обложка альбома",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Accent, modifier = Modifier.size(22.dp))
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(
                snapshot.title,
                color = MainText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                snapshot.artist,
                color = MutedText,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(modifier = Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { animProgress },
                modifier = Modifier.fillMaxSize(),
                color = Accent,
                trackColor = Color.White.copy(alpha = 0.14f),
                strokeWidth = 2.5.dp
            )
            IconButton(
                onClick = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = MainText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        IconButton(onClick = { controller?.seekToNextMediaItem() }) {
            Icon(Icons.Filled.SkipNext, contentDescription = "Следующий трек", tint = MainText)
        }
    }
}

@Composable
private fun NowPlayingScreen(
    snapshot: PlayerSnapshot,
    track: AudioTrack?,
    controller: MediaController?,
    audioSessionId: Int,
    context: Context,
    onBack: () -> Unit
) {
    var showEqualizer by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyrics by remember { mutableStateOf<LyricsResult?>(null) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsError by remember { mutableStateOf<String?>(null) }
    val lyricsListState = rememberLazyListState()
    var manualScrollPauseUntil by remember { mutableLongStateOf(0L) }
    val lyricsNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    manualScrollPauseUntil = System.currentTimeMillis() + 3500L
                }
                return Offset.Zero
            }
        }
    }
    if (showEqualizer) {
        BackHandler { showEqualizer = false }
        EqualizerScreen(audioSessionId = audioSessionId, onBack = { showEqualizer = false })
        return
    }

    LaunchedEffect(showLyrics, snapshot.title, snapshot.artist, snapshot.durationMs) {
        if (showLyrics) {
            manualScrollPauseUntil = 0L
            lyricsLoading = true
            lyricsError = null
            lyrics = try {
                withContext(Dispatchers.IO) {
                    LyricsRepository(context).find(snapshot.title, snapshot.artist, snapshot.album ?: track?.album, snapshot.durationMs)
                }
            } catch (e: Exception) {
                lyricsError = e.message
                null
            }
            if (lyrics == null && lyricsError == null) lyricsError = "Текст для этой версии песни не найден."
            lyricsLoading = false
        }
    }

    var dragging by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    val duration = snapshot.durationMs.coerceAtLeast(1L)
    val sliderValue = if (dragging) sliderPosition else snapshot.positionMs.toFloat().coerceIn(0f, duration.toFloat())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("‹  БИБЛИОТЕКА", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.clickable(onClick = onBack).padding(vertical = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("LYRICS", color = if (showLyrics) Accent else MutedText, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showLyrics = !showLyrics; lyrics = null }.padding(end = 12.dp))
                Text("EQ", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showEqualizer = true }.padding(end = 12.dp))
                Text("NOW PLAYING", color = MutedText, fontSize = 10.sp, letterSpacing = 1.7.sp)
            }
        }

        if (showLyrics) {
            val syncedLines = lyrics?.lines.orEmpty()
            val activeLine = if (syncedLines.isNotEmpty()) {
                syncedLines.indexOfLast { it.timeMs <= snapshot.positionMs }
            } else -1

            // Новый текст (другой трек) начинаем показывать с самого верха.
            LaunchedEffect(lyrics) { lyricsListState.scrollToItem(0) }

            LaunchedEffect(activeLine, syncedLines.size, showLyrics) {
                if (!showLyrics || syncedLines.isEmpty() || activeLine < 0) return@LaunchedEffect

                // Пока пользователь листает руками, ждём. Пауза продлевается при каждом касании,
                // а когда истекла, текст сам возвращается к текущей строке (не ждёт следующей).
                while (true) {
                    val wait = manualScrollPauseUntil - System.currentTimeMillis()
                    if (wait <= 0L) break
                    delay(wait)
                }

                // Ждём, пока список реально измерен (при первом показе лирики размер ещё 0).
                snapshotFlow { lyricsListState.layoutInfo.viewportSize.height }.first { it > 0 }
                // Активная строка становится крупнее: даём два кадра, чтобы размер обновился.
                withFrameNanos { }
                withFrameNanos { }

                val info = lyricsListState.layoutInfo
                val visible = info.visibleItemsInfo
                val itemH = visible.firstOrNull { it.index == activeLine }?.size
                    ?: if (visible.isNotEmpty()) visible.sumOf { it.size } / visible.size else 0
                // Центр окна с учётом отступов списка (contentPadding).
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                lyricsListState.animateScrollToItem(activeLine, scrollOffset = -(center - itemH / 2))
            }

            Text("СИНХРОНИЗИРОВАННЫЙ ТЕКСТ", color = MutedText, fontSize = 10.sp, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(6.dp))
            when {
                lyricsLoading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Accent)
                }
                syncedLines.isNotEmpty() -> BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    LazyColumn(
                        state = lyricsListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(lyricsNestedScroll),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        // отступ в половину высоты окна: так любая строка, даже первая и последняя, может встать по центру
                        contentPadding = PaddingValues(vertical = maxHeight / 2)
                    ) {
                        itemsIndexed(syncedLines) { index, line ->
                            Text(
                                line.text.ifBlank { "♪" },
                                color = if (index == activeLine) Accent else MutedText,
                                fontSize = if (index == activeLine) 21.sp else 16.sp,
                                fontWeight = if (index == activeLine) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        manualScrollPauseUntil = 0L
                                        controller?.seekTo(line.timeMs)
                                    }
                                    .padding(vertical = 10.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
                lyrics?.plainLyrics != null -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(vertical = 18.dp)
                ) {
                    item { Text(lyrics!!.plainLyrics!!, color = MutedText, fontSize = 15.sp, lineHeight = 23.sp) }
                }
                else -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(lyricsError ?: "Текст пока недоступен", color = MutedText)
                }
            }
            Spacer(Modifier.height(10.dp))
        } else {
            Spacer(Modifier.weight(0.5f))
            AlbumArt(snapshot.artworkUri ?: track?.artworkUri, Modifier.fillMaxWidth(0.82f).aspectRatio(1f))
            Spacer(Modifier.height(28.dp))
        }

        Text(snapshot.title, color = MainText, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(7.dp))
        Text(snapshot.artist, color = MutedText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

        Spacer(Modifier.height(24.dp))
        Slider(
            value = sliderValue,
            onValueChange = {
                dragging = true
                sliderPosition = it
            },
            onValueChangeFinished = {
                controller?.seekTo(sliderPosition.toLong())
                dragging = false
            },
            valueRange = 0f..duration.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Accent,
                activeTrackColor = Accent,
                inactiveTrackColor = PanelLight
            )
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(if (dragging) sliderPosition.toLong() else snapshot.positionMs), color = MutedText, fontSize = 11.sp)
            Text(formatTime(snapshot.durationMs), color = MutedText, fontSize = 11.sp)
        }

        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { controller?.shuffleModeEnabled = !(controller?.shuffleModeEnabled ?: false) }) {
                Icon(Icons.Filled.Shuffle, contentDescription = "Перемешать", tint = if (snapshot.shuffleEnabled) Accent else MutedText, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = { controller?.seekToPreviousMediaItem() }, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Предыдущий трек", tint = MainText, modifier = Modifier.size(36.dp))
            }
            IconButton(
                onClick = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .background(Accent)
            ) {
                Icon(
                    if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Background,
                    modifier = Modifier.size(38.dp)
                )
            }
            IconButton(onClick = { controller?.seekToNextMediaItem() }, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Следующий трек", tint = MainText, modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = {
                controller?.let {
                    it.repeatMode = when (it.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
            }) {
                val icon = if (snapshot.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat
                Icon(icon, contentDescription = "Повтор", tint = if (snapshot.repeatMode != Player.REPEAT_MODE_OFF) Accent else MutedText, modifier = Modifier.size(22.dp))
            }
        }

        if (showLyrics) {
            Spacer(Modifier.height(12.dp))
        } else {
            Spacer(Modifier.weight(0.7f))
        }
    }
}

@Composable
private fun EqualizerScreen(audioSessionId: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val equalizer = remember(audioSessionId) { LunaEqualizer.obtain(context, audioSessionId) }

    val bandCount = remember(equalizer) { equalizer?.numberOfBands?.toInt() ?: 0 }
    val levelRange = remember(equalizer) {
        equalizer?.bandLevelRange ?: shortArrayOf(-1500, 1500)
    }
    var levels by remember(equalizer) {
        mutableStateOf(
            List(bandCount) { band ->
                runCatching { equalizer?.getBandLevel(band.toShort())?.toFloat()?.div(100f) ?: 0f }
                    .getOrDefault(0f)
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹  НАЗАД", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onBack).padding(vertical = 14.dp))
            Text("EQUALIZER", color = MutedText, fontSize = 10.sp, letterSpacing = 1.7.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text("Настрой звук", color = MainText, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Системный эквалайзер устройства", color = MutedText, fontSize = 13.sp)
        Spacer(Modifier.height(25.dp))

        if (equalizer == null || bandCount == 0) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    if (audioSessionId <= 0) "Сначала запусти воспроизведение трека."
                    else "Эквалайзер недоступен на этом устройстве.",
                    color = MutedText,
                    fontSize = 14.sp
                )
            }
        } else {
            for (band in 0 until bandCount) {
                val frequency = runCatching { equalizer.getCenterFreq(band.toShort()) / 1000 }
                    .getOrDefault(0)
                val label = if (frequency >= 1000) "${"%.1f".format(frequency / 1000f)} kHz" else "$frequency Hz"
                val minDb = levelRange[0].toFloat() / 100f
                val maxDb = levelRange[1].toFloat() / 100f
                val value = levels.getOrElse(band) { 0f }.coerceIn(minDb, maxDb)

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                    Text(label, color = MainText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(62.dp))
                    Slider(
                        value = value,
                        onValueChange = { newValue ->
                            val updated = levels.toMutableList()
                            updated[band] = newValue
                            levels = updated
                            LunaEqualizer.setBand(context, band, (newValue * 100f).toInt().toShort())
                        },
                        valueRange = minDb..maxDb,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = PanelLight)
                    )
                    Text("${if (value > 0) "+" else ""}${"%.1f".format(value)}", color = MutedText, fontSize = 11.sp, modifier = Modifier.width(45.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    LunaEqualizer.reset(context)
                    levels = List(bandCount) { band ->
                        runCatching { equalizer.getBandLevel(band.toShort()).toFloat() / 100f }.getOrDefault(0f)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = MainText)
            ) {
                Text("СБРОСИТЬ НАСТРОЙКИ")
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Эффект зависит от аудиодвижка и прошивки телефона. Не все устройства поддерживают одинаковые полосы и диапазоны.",
            color = MutedText,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(bottom = 20.dp)
        )
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = (milliseconds.coerceAtLeast(0L) / 1000L)
    val minutes = seconds / 60L
    val remainder = seconds % 60L
    return "%d:%02d".format(minutes, remainder)
}
