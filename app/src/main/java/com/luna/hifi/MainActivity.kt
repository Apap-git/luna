@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val controllerState = mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Режим AMOLED читаем до первого кадра, чтобы приложение сразу открылось чёрным.
        LunaPalette.amoled = AppPreferences(this).amoledBlack
        connectToPlaybackService()

        setContent {
            // Системные панели и фон окна под цвет приложения (на Android 15+ панели и так прозрачные).
            val windowColor = LunaPalette.background.toArgb()
            SideEffect {
                window.statusBarColor = windowColor
                window.navigationBarColor = windowColor
                window.decorView.setBackgroundColor(windowColor)
            }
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
private fun LunaApp(context: Context, controller: MediaController?) {
    var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
    var tracks by remember { mutableStateOf(emptyList<AudioTrack>()) }
    var search by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(AppPreferences(context).librarySort) }
    var sortDescending by remember { mutableStateOf(AppPreferences(context).librarySortDescending) }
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
            AutoTags.start(context, tracks)
        }
    }

    // Авто-названия применяем, только когда список не крутят: иначе строки прыгают под пальцем.
    LaunchedEffect(AutoTags.version) {
        if (AutoTags.version == 0) return@LaunchedEffect
        snapshotFlow { libraryListState.isScrollInProgress }.first { !it }
        LibraryRevision.value++
    }

    // После переименования и удаления обновляем список и очередь плеера.
    LaunchedEffect(LibraryRevision.value) {
        if (LibraryRevision.value == 0 || !hasPermission) return@LaunchedEffect
        val fresh = withContext(Dispatchers.IO) { queryAudioTracks(context) }
        tracks = fresh
        val player = controller ?: return@LaunchedEffect
        val byId = fresh.associateBy { it.uri.toString() }
        for (index in player.mediaItemCount - 1 downTo 0) {
            val item = player.getMediaItemAt(index)
            if (item.mediaId == LibraryRevision.deleted) {
                player.removeMediaItem(index)
                continue
            }
            val track = byId[item.mediaId] ?: continue
            if (track.title != item.mediaMetadata.title?.toString() || track.artist != item.mediaMetadata.artist?.toString() || track.artworkUri != item.mediaMetadata.artworkUri) {
                player.replaceMediaItem(index, track.toMediaItem())
            }
        }
    }

    LaunchedEffect(controller) {
        if (controller != null) {
            while (isActive) {
                snapshot = controller.toSnapshot()
                AutoTags.current = controller.currentMediaItem?.mediaId
                audioSessionId = context.getSharedPreferences("luna_audio", Context.MODE_PRIVATE)
                    .getInt("audio_session_id", 0)
                audioFormatInfo = AudioFormatInfo.load(context)
                delay(450)
            }
        } else {
            snapshot = PlayerSnapshot()
        }
    }

    val filteredTracks = remember(tracks, search, sort, sortDescending) {
        val found = if (search.isBlank()) tracks
        else tracks.filter {
            it.title.contains(search, ignoreCase = true) ||
                it.artist.contains(search, ignoreCase = true) ||
                it.album.contains(search, ignoreCase = true)
        }
        sortTracks(found, sort, sortDescending)
    }

    val currentTrack = tracks.firstOrNull { it.uri.toString() == controller?.currentMediaItem?.mediaId }

    // Заставка показывается один раз при запуске (после поворота экрана не повторяется).
    var showSplash by rememberSaveable { mutableStateOf(true) }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Box(modifier = Modifier.fillMaxSize()) {
            SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                val sharedScope = this
                Box(modifier = Modifier.fillMaxSize()) {
                    // Фон экрана плеера: размытая обложка и свечение её цвета. Лежит под всем остальным.
                    PlayerAmbient(
                        artworkUri = snapshot.artworkUri ?: currentTrack?.artworkUri,
                        // В режиме AMOLED свечения нет совсем: пиксели под плеером должны быть выключены.
                    visible = showNowPlaying && !LunaPalette.amoled
                    )
                    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        Header(transparent = showNowPlaying)

                        // Ряд вкладок плавно сворачивается, когда открывается экран плеера, и так же возвращается.
                        AnimatedVisibility(
                            visible = !showNowPlaying,
                            enter = fadeIn(tween(durationMillis = 220)) +
                                expandVertically(animationSpec = tween(durationMillis = 280, easing = LunaEaseOut)),
                            exit = fadeOut(tween(durationMillis = 120)) +
                                shrinkVertically(animationSpec = tween(durationMillis = 240, easing = LunaEaseIn))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val tabs = listOf(
                                    "МУЗЫКА" to (!showDiscover && !showAudioLab && !showSettings),
                                    "DISCOVER" to showDiscover,
                                    "AUDIO LAB" to showAudioLab,
                                    "SETTINGS" to showSettings
                                )
                                tabs.forEachIndexed { index, (label, selected) ->
                                    // Цвет кнопки перетекает, а не щёлкает.
                                    val tabBackground by animateColorAsState(
                                        targetValue = if (selected) Accent else PanelLight,
                                        animationSpec = tween(durationMillis = 260),
                                        label = "tabBackground"
                                    )
                                    val tabContent by animateColorAsState(
                                        targetValue = if (selected) Background else MainText,
                                        animationSpec = tween(durationMillis = 260),
                                        label = "tabContent"
                                    )
                                    val tabSource = remember { MutableInteractionSource() }
                                    Button(
                                        interactionSource = tabSource,
                                        onClick = {
                                            showDiscover = index == 1
                                            showAudioLab = index == 2
                                            showSettings = index == 3
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tabBackground,
                                            contentColor = tabContent
                                        ),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f).pressScale(tabSource, 0.92f)
                                    ) { Text(label, fontSize = 9.sp, maxLines = 1) }
                                }
                            }
                        }

                        // место под плавающую капсулу мини-плеера (чтобы низ экранов не прятался под ней)
                        val miniPlayerSpace = if (snapshot.hasMedia) 84.dp else 0.dp

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            // Какой экран показываем. Порядок важен: плеер перекрывает всё остальное.
                            val screen = when {
                                showNowPlaying -> LunaScreen.NowPlaying
                                showDiscover -> LunaScreen.Discover
                                showAudioLab -> LunaScreen.AudioLab
                                showSettings -> LunaScreen.Settings
                                else -> LunaScreen.Library
                            }

                            // Раньше тут был голый if/else, и экраны сменялись мгновенно. Теперь смену ведёт AnimatedContent.
                            // Состояние Library и Discover поднято наверх (libraryListState, discoverState), поэтому не теряется.
                            AnimatedContent(
                                targetState = screen,
                                modifier = Modifier.fillMaxSize(),
                                transitionSpec = { screenTransition(initialState, targetState) },
                                label = "screen"
                            ) { target ->
                                // Внутри when берём именно target, а не screen: уходящий экран должен дорисоваться как был.
                                when (target) {
                                    LunaScreen.NowPlaying -> {
                                        NowPlayingScreen(
                                            snapshot = snapshot,
                                            track = currentTrack,
                                            controller = controller,
                                            audioSessionId = audioSessionId,
                                            context = context,
                                            formatInfo = audioFormatInfo,
                                            onBack = { showNowPlaying = false },
                                            sharedScope = sharedScope,
                                            visibilityScope = this@AnimatedContent
                                        )
                                    }
                                    LunaScreen.Discover -> {
                                        Box(Modifier.fillMaxSize().padding(bottom = miniPlayerSpace)) {
                                            DiscoverScreen(
                                                context = context,
                                                controller = controller,
                                                state = discoverState,
                                                onTrackStarted = { showNowPlaying = true }
                                            )
                                        }
                                    }
                                    LunaScreen.AudioLab -> {
                                        Box(Modifier.fillMaxSize().padding(bottom = miniPlayerSpace)) {
                                            if (AppPreferences(context).audioLabEnabled) {
                                                AudioLabScreen(audioSessionId = audioSessionId)
                                            } else {
                                                Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.Center) {
                                                    Text("Audio Lab выключен в настройках.", color = MainText)
                                                }
                                            }
                                        }
                                    }
                                    LunaScreen.Settings -> {
                                        Box(Modifier.fillMaxSize().padding(bottom = miniPlayerSpace)) {
                                            SettingsScreen(context)
                                        }
                                    }
                                    LunaScreen.Library -> {
                                        if (!hasPermission) {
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
                                                sort = sort,
                                                sortDescending = sortDescending,
                                                onSortChange = { picked, descending ->
                                                    sort = picked
                                                    sortDescending = descending
                                                    AppPreferences(context).librarySort = picked
                                                    AppPreferences(context).librarySortDescending = descending
                                                },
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
                                    }
                                }
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = snapshot.hasMedia && !showNowPlaying,
                                enter = slideInVertically(
                                    animationSpec = spring(
                                        dampingRatio = 0.75f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) { it } + fadeIn(),
                                // Уходит только гаснув, без съезжания вниз: иначе обложка, которая вылетает из капсулы, стартовала бы с уезжающего места.
                                exit = fadeOut(tween(durationMillis = 160)),
                                modifier = Modifier.align(Alignment.BottomCenter)
                            ) {
                                MiniPlayer(
                                    snapshot = snapshot,
                                    track = currentTrack,
                                    controller = controller,
                                    onOpen = { showNowPlaying = true },
                                    sharedScope = sharedScope,
                                    visibilityScope = this
                                )
                            }
                        }
                    }
                }
            }
            if (showSplash) {
                LunaSplash(onFinished = { showSplash = false })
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
