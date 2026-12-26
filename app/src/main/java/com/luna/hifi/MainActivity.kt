@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

private val Background: Color get() = LunaPalette.background
private val Panel: Color get() = LunaPalette.panel
private val PanelLight: Color get() = LunaPalette.panelLight
private val Accent = LunaAccent
private val MainText = Color(0xFFF4F6F8)
private val MutedText = Color(0xFF929BA8)

private data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
    val artworkUri: Uri?,
    val format: String = ""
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

/** Какой экран сейчас на виду. Порядок первых четырёх совпадает с порядком вкладок: по нему выбирается сторона анимации. */
private enum class LunaScreen { Library, Discover, AudioLab, Settings, NowPlaying }

// Кривые из Material 3 Expressive: быстрый старт и долгое мягкое торможение при появлении, разгон при уходе.
private val LunaEaseOut = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val LunaEaseIn = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * Анимация между экранами.
 * - Вкладки: новый экран выезжает со стороны, куда ты «идёшь» (вправо по вкладкам: слева направо), старый уходит в обратную.
 * - Плеер: выезжает снизу и уезжает вниз.
 * Уходящий экран гаснет быстро, а новый проявляется чуть позже («fade through»), поэтому два экрана не наслаиваются кашей.
 */
private fun screenTransition(from: LunaScreen, to: LunaScreen): ContentTransform {
    if (to == LunaScreen.NowPlaying) {
        val enter = slideInVertically(
            animationSpec = tween(durationMillis = 380, easing = LunaEaseOut)
        ) { it / 8 } + fadeIn(tween(durationMillis = 280, delayMillis = 70))
        return enter togetherWith fadeOut(tween(durationMillis = 140))
    }
    if (from == LunaScreen.NowPlaying) {
        val exit = slideOutVertically(
            animationSpec = tween(durationMillis = 280, easing = LunaEaseIn)
        ) { it / 8 } + fadeOut(tween(durationMillis = 150))
        return fadeIn(tween(durationMillis = 260, delayMillis = 100)) togetherWith exit
    }
    val direction = if (to.ordinal > from.ordinal) 1 else -1
    val enter = slideInHorizontally(
        animationSpec = tween(durationMillis = 340, easing = LunaEaseOut)
    ) { fullWidth -> direction * fullWidth / 6 } + fadeIn(tween(durationMillis = 240, delayMillis = 90))
    val exit = slideOutHorizontally(
        animationSpec = tween(durationMillis = 240, easing = LunaEaseIn)
    ) { fullWidth -> -direction * fullWidth / 10 } + fadeOut(tween(durationMillis = 120))
    return enter togetherWith exit
}

/** Общий ключ обложки: по нему Compose понимает, какую обложку в капсуле и на экране плеера «склеить». */
private const val CoverSharedKey = "luna-cover"

/**
 * Форма обложки зависит от её размера. Маленькая (как в капсуле, 46dp) это круг,
 * большая (на экране плеера) это скруглённый квадрат. Пока обложка летит и растёт,
 * радиус плавно меняется вместе с размером, поэтому круг перетекает в квадрат без щелчка.
 */
private object CoverMorphShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = minOf(size.width, size.height)
        val small = with(density) { 46.dp.toPx() }
        val large = with(density) { 240.dp.toPx() }
        val bigRadius = with(density) { 20.dp.toPx() }
        // 0 = размер капсулы (круг), 1 = уже крупная обложка (скруглённый квадрат)
        val t = ((side - small) / (large - small)).coerceIn(0f, 1f)
        val radius = (side / 2f) * (1f - t) + bigRadius * t
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, radius, radius))
    }
}

// Если обложки нет или она чёрно-белая: спокойный холодный оттенок вместо кислотного.
private val NeutralGlow = Color(0xFF3B4658)

/**
 * Достаёт из обложки один выразительный цвет для свечения. Без библиотеки Palette:
 * уменьшаем обложку до 48x48, выкидываем серые и тёмные пиксели, делим остальные на 12 цветовых «корзин»
 * по оттенку (вес = насыщенность * яркость) и берём самую весомую. Потом подтягиваем насыщенность и яркость,
 * чтобы свечение смотрелось хорошо и на тёмной, и на светлой обложке. Возвращает null, если цвета нет.
 */
private suspend fun extractCoverColor(context: Context, uri: Uri): Color? = withContext(Dispatchers.IO) {
    try {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(48)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request)
        val drawable = (result as? SuccessResult)?.drawable ?: return@withContext null
        val bitmap = drawable.toBitmap(48, 48)
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val weight = FloatArray(12)
        val sumR = FloatArray(12)
        val sumG = FloatArray(12)
        val sumB = FloatArray(12)
        val hsv = FloatArray(3)
        for (p in pixels) {
            if (android.graphics.Color.alpha(p) < 200) continue
            android.graphics.Color.colorToHSV(p, hsv)
            if (hsv[1] < 0.22f || hsv[2] < 0.20f) continue
            val pixelWeight = hsv[1] * hsv[2]
            val bucket = (hsv[0] / 30f).toInt().coerceIn(0, 11)
            weight[bucket] += pixelWeight
            sumR[bucket] += android.graphics.Color.red(p) * pixelWeight
            sumG[bucket] += android.graphics.Color.green(p) * pixelWeight
            sumB[bucket] += android.graphics.Color.blue(p) * pixelWeight
        }

        var best = -1
        var bestWeight = 0f
        for (i in 0 until 12) {
            if (weight[i] > bestWeight) {
                bestWeight = weight[i]
                best = i
            }
        }
        if (best < 0) return@withContext null

        val r = (sumR[best] / weight[best]).toInt().coerceIn(0, 255)
        val g = (sumG[best] / weight[best]).toInt().coerceIn(0, 255)
        val b = (sumB[best] / weight[best]).toInt().coerceIn(0, 255)
        android.graphics.Color.RGBToHSV(r, g, b, hsv)
        hsv[1] = hsv[1].coerceIn(0.45f, 0.9f)
        hsv[2] = hsv[2].coerceIn(0.55f, 0.95f)
        Color(android.graphics.Color.HSVToColor(hsv))
    } catch (e: Exception) {
        null
    }
}

/**
 * Фон экрана плеера: размытая обложка, мягкое свечение её главного цвета, которое медленно дрейфует,
 * и затемнение к низу, чтобы кнопки и текст читались. При смене трека обложка и цвет перетекают друг в друга.
 * Лайм остаётся акцентом кнопок и ползунков, а фон подкрашивается от обложки.
 */
@Composable
private fun PlayerAmbient(artworkUri: Uri?, visible: Boolean) {
    val context = LocalContext.current

    var tint by remember { mutableStateOf(NeutralGlow) }
    LaunchedEffect(artworkUri) {
        tint = if (artworkUri == null) NeutralGlow else (extractCoverColor(context, artworkUri) ?: NeutralGlow)
    }
    val animatedTint by animateColorAsState(
        targetValue = tint,
        animationSpec = tween(durationMillis = 900),
        label = "ambientTint"
    )
    val ambientAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "ambientAlpha"
    )

    // Когда плеер закрыт и фон уже погас, он вообще не рисуется и не тратит батарею.
    if (ambientAlpha > 0.001f) {
        Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = ambientAlpha }) {
            // Размытие через RenderEffect есть только с Android 12 (API 31). Ниже рисуем одно свечение без картинки.
            if (Build.VERSION.SDK_INT >= 31) {
                Crossfade(
                    targetState = artworkUri,
                    animationSpec = tween(durationMillis = 700),
                    label = "ambientCover"
                ) { uri ->
                    if (uri != null) {
                        // Достаточно крошечной копии обложки: после растягивания и размытия разницы не видно, а работы в разы меньше.
                        val request = remember(uri) {
                            ImageRequest.Builder(context).data(uri).size(192).build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(24.dp)
                                .graphicsLayer { alpha = 0.5f }
                        )
                    }
                }
            }

            // Свечение: большое радиальное пятно цвета обложки, которое очень медленно плывёт по экрану.
            val drift = rememberInfiniteTransition(label = "ambientDrift")
            val driftProgress by drift.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 18000, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "ambientDriftProgress"
            )
            Box(
                modifier = Modifier.fillMaxSize().drawBehind {
                    val center = Offset(
                        x = size.width * (0.25f + 0.5f * driftProgress),
                        y = size.height * (0.16f + 0.12f * driftProgress)
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(animatedTint.copy(alpha = 0.5f), animatedTint.copy(alpha = 0f)),
                            center = center,
                            radius = maxOf(size.width, size.height) * 0.8f
                        )
                    )
                }
            )

            // Затемнение к низу: сверху виден цвет, снизу плавно переходит в фон приложения.
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Background.copy(alpha = 0f),
                        0.45f to Background.copy(alpha = 0.55f),
                        1f to Background
                    )
                )
            )
        }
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
            if (track.title != item.mediaMetadata.title?.toString() || track.artist != item.mediaMetadata.artist?.toString()) {
                player.replaceMediaItem(index, track.toMediaItem())
            }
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
                                                AudioLabScreen(audioSessionId = audioSessionId, formatInfo = audioFormatInfo)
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

private fun queryAudioTracks(context: Context): List<AudioTrack> {
    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.MIME_TYPE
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

        val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idColumn)
            val albumId = cursor.getLong(albumIdColumn)
            val contentUri = Uri.withAppendedPath(collection, id.toString())
            val artwork = if (albumId > 0) {
                Uri.parse("content://media/external/audio/albumart/$albumId")
            } else null

            result += AudioTrack(
                id = id,
                title = cursor.getString(titleColumn)?.takeIf { it.isNotBlank() }?.let(::decodeTrackName) ?: "Без названия",
                artist = cursor.getString(artistColumn)?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }?.let(::decodeTrackName) ?: "Неизвестный исполнитель",
                album = cursor.getString(albumColumn).orEmpty(),
                durationMs = cursor.getLong(durationColumn),
                uri = contentUri,
                artworkUri = artwork,
                format = formatLabel(cursor.getString(mimeColumn))
            )
        }
    }

    return result.map {
        it.copy(title = TrackNames.title(context, it.uri) ?: it.title, artist = TrackNames.artist(context, it.uri) ?: it.artist)
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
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
private fun Header(transparent: Boolean = false) {
    // Над экраном плеера шапка прозрачная, чтобы свечение от обложки шло сплошным фоном без тёмной полосы.
    val headerBackground by animateColorAsState(
        targetValue = if (transparent) Background.copy(alpha = 0f) else Background,
        animationSpec = tween(durationMillis = 400),
        label = "headerBackground"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerBackground)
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
                        onClick = { if (controllerReady) onTrackClick(index) },
                        // animateItem: строки плавно переезжают и проявляются при поиске. cascadeIn: каскад при первом показе.
                        modifier = Modifier.animateItem().cascadeIn(index)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: AudioTrack, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressScale(source, 0.97f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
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
        Text(listOf(track.format, formatTime(track.durationMs)).filter { it.isNotBlank() }.joinToString(" · "), color = MutedText, fontSize = 11.sp)
        TrackMenu(track.uri, track.title, track.artist)
    }
}

@Composable
private fun AlbumArt(uri: Uri?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(13.dp)) {
    Box(
        modifier = modifier
            .clip(shape)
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

/** Скорость пластинки: один оборот за 12 секунд. */
private const val VINYL_DEGREES_PER_SECOND = 30f

@Composable
private fun MiniPlayer(
    snapshot: PlayerSnapshot,
    track: AudioTrack?,
    controller: MediaController?,
    onOpen: () -> Unit,
    sharedScope: SharedTransitionScope,
    visibilityScope: AnimatedVisibilityScope
) {
    // Обложка-пластинка: при старте разгоняется, при паузе не встаёт как вкопанная, а докручивается по инерции.
    // Угол копим по кадрам из текущей скорости; когда скорость стала нулевой, цикл заканчивается и не тратит батарею.
    var angle by remember { mutableFloatStateOf(0f) }
    val spinSpeed = remember { Animatable(0f) }
    LaunchedEffect(snapshot.isPlaying) {
        coroutineScope {
            launch {
                spinSpeed.animateTo(
                    targetValue = if (snapshot.isPlaying) VINYL_DEGREES_PER_SECOND else 0f,
                    animationSpec = tween(durationMillis = if (snapshot.isPlaying) 700 else 1600, easing = LunaEaseOut)
                )
            }
            var last = withFrameNanos { it }
            while (snapshot.isPlaying || spinSpeed.value > 0.3f) {
                val now = withFrameNanos { it }
                angle = (angle + spinSpeed.value * (now - last) / 1_000_000_000f) % 360f
                last = now
            }
        }
    }

    val targetProgress = if (snapshot.durationMs > 0) {
        (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animProgress by animateFloatAsState(targetValue = targetProgress, label = "miniProgress")
    val artUri = snapshot.artworkUri ?: track?.artworkUri
    // Обложка капсулы и обложка на экране плеера связаны общим ключом: при открытии плеера она «летит» между ними.
    val coverShared = with(sharedScope) {
        Modifier.sharedElement(
            rememberSharedContentState(key = CoverSharedKey),
            animatedVisibilityScope = visibilityScope
        )
    }

    Row(
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(LunaPalette.capsule)
            .border(1.dp, PanelLight, RoundedCornerShape(32.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = coverShared
                .size(46.dp)
                .graphicsLayer { rotationZ = angle }
                .clip(CoverMorphShape)
                .background(Brush.linearGradient(listOf(Color(0xFF273447), Color(0xFF111820))))
                .border(2.dp, Accent, CoverMorphShape),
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
            SpringIconButton(
                onClick = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                modifier = Modifier.size(36.dp)
            ) {
                PlayPauseMorph(isPlaying = snapshot.isPlaying, tint = MainText, modifier = Modifier.size(16.dp))
            }
        }

        SpringIconButton(onClick = { controller?.seekToNextMediaItem() }) {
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
    onBack: () -> Unit,
    sharedScope: SharedTransitionScope,
    visibilityScope: AnimatedVisibilityScope
) {
    var showEqualizer by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    // Оформление лирики (панель «Aa») запоминается на телефоне и применяется ко всем трекам.
    val preferences = remember { AppPreferences(context) }
    var lyricStyle by remember { mutableStateOf(preferences.lyricStyle) }
    var stylePanelOpen by remember { mutableStateOf(false) }
    // Колесо выбора цвета: открыто ли, и где стоит кружок, из которого оно вырастает.
    var colorWheelOpen by remember { mutableStateOf(false) }
    var dotCenter by remember { mutableStateOf(Offset.Zero) }
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var lyrics by remember { mutableStateOf<LyricsResult?>(null) }
    var showTranslation by remember { mutableStateOf(preferences.translationEnabled) }
    var translations by remember { mutableStateOf(emptyMap<String, String>()) }
    var translationStatus by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showTranslation, showLyrics, lyrics) {
        translations = emptyMap()
        translationStatus = null
        val texts = lyrics?.lines?.map { it.text }.orEmpty()
        if (!showTranslation || !showLyrics || texts.isEmpty()) return@LaunchedEffect
        translationStatus = "ПЕРЕВОЖУ… МОДЕЛЬ КАЧАЕТСЯ ОДИН РАЗ"
        try {
            translations = LyricsTranslator.toRussian(texts)
            translationStatus = null
        } catch (cancelled: kotlin.coroutines.cancellation.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            translationStatus = "ПЕРЕВОД НЕ ВЫШЕЛ: ВКЛЮЧИ VPN И НАЖМИ RU ДВАЖДЫ"
        }
    }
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
    // Кнопка «назад» сначала закрывает панель настроек лирики, и только потом сам плеер.
    BackHandler(enabled = showLyrics && stylePanelOpen) { stylePanelOpen = false }
    // Колесо открыто поверх всего, поэтому «назад» закрывает его первым.
    BackHandler(enabled = showLyrics && colorWheelOpen) { colorWheelOpen = false }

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

    Box(modifier = Modifier.fillMaxSize().onGloballyPositioned { overlayOrigin = it.positionInRoot() }) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("‹  БИБЛИОТЕКА", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.clickable(onClick = onBack).padding(vertical = 12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showLyrics) {
                        RainbowDot(
                            color = Color(lyricStyle.colorArgb),
                            onClick = { colorWheelOpen = true },
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .onGloballyPositioned {
                                    dotCenter = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
                                }
                        )
                        Text("Aa", color = if (stylePanelOpen) Accent else MutedText, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { stylePanelOpen = !stylePanelOpen }.padding(end = 12.dp))
                    }
                    if (showLyrics) {
                        Text("RU", color = if (showTranslation) Accent else MutedText, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showTranslation = !showTranslation; preferences.translationEnabled = showTranslation }.padding(end = 12.dp))
                    }
                    Text("LYRICS", color = if (showLyrics) Accent else MutedText, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showLyrics = !showLyrics; lyrics = null; stylePanelOpen = false; colorWheelOpen = false }.padding(end = 12.dp))
                    Text("EQ", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showEqualizer = true }.padding(end = 12.dp))
                }
            }

            if (showLyrics) {
                // Строки LRC превращаем в строки с таймингами слов (настоящими, если они есть в LRC, иначе рассчитанными).
                val timedLines = remember(lyrics, snapshot.durationMs) {
                    LyricTiming.build(lyrics?.lines.orEmpty(), snapshot.durationMs)
                }
                // Позиция, которая обновляется на каждый кадр (плеер отдаёт её только раз в ~450 мс).
                val smoothPosition = rememberSmoothPosition(snapshot.positionMs, snapshot.isPlaying)
                // Активная строка пересчитывается по кадрам, но экран перекомпонуется только когда номер реально сменился.
                // На следующую строку переходим, лишь когда в текущей допето последнее слово (см. LyricTiming.activeLine).
                val activeLine by remember(timedLines) {
                    derivedStateOf { LyricTiming.activeLine(timedLines, smoothPosition.longValue) }
                }

                // Новый текст (другой трек) начинаем показывать с самого верха.
                LaunchedEffect(lyrics) { lyricsListState.scrollToItem(0) }

                LaunchedEffect(activeLine, timedLines.size, showLyrics, stylePanelOpen, lyricStyle.copy(colorArgb = 0)) {
                    if (!showLyrics || timedLines.isEmpty() || activeLine < 0) return@LaunchedEffect

                    // Пока пользователь листает руками, ждём. Пауза продлевается при каждом касании,
                    // а когда истекла, текст сам возвращается к текущей строке (не ждёт следующей).
                    while (true) {
                        val wait = manualScrollPauseUntil - System.currentTimeMillis()
                        if (wait <= 0L) break
                        delay(wait)
                    }

                    // Ждём, пока высота окна списка устоится: при первом показе она ещё 0, а панель настроек
                    // несколько кадров плавно сворачивает и разворачивает список. Центрируем строку, только когда
                    // высота не менялась 3 кадра подряд.
                    var lastHeight = -1
                    var stableFrames = 0
                    while (stableFrames < 3) {
                        withFrameNanos { }
                        val height = lyricsListState.layoutInfo.viewportSize.height
                        if (height > 0 && height == lastHeight) {
                            stableFrames++
                        } else {
                            stableFrames = 0
                            lastHeight = height
                        }
                    }

                    val info = lyricsListState.layoutInfo
                    val visible = info.visibleItemsInfo
                    val itemH = visible.firstOrNull { it.index == activeLine }?.size
                        ?: if (visible.isNotEmpty()) visible.sumOf { it.size } / visible.size else 0
                    // Центр окна с учётом отступов списка (contentPadding).
                    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                    lyricsListState.animateScrollToItem(activeLine, scrollOffset = -(center - itemH / 2))
                }

                Text(translationStatus ?: if (translations.isNotEmpty()) "СИНХРОНИЗИРОВАННЫЙ ТЕКСТ · ПЕРЕВОД GOOGLE" else "СИНХРОНИЗИРОВАННЫЙ ТЕКСТ", color = MutedText, fontSize = 10.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(6.dp))
                when {
                    lyricsLoading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent)
                    }
                    timedLines.isNotEmpty() -> BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                        LazyColumn(
                            state = lyricsListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(lyricsNestedScroll),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            // отступ в половину высоты окна: так любая строка, даже первая и последняя, может встать по центру
                            contentPadding = PaddingValues(vertical = maxHeight / 2)
                        ) {
                            itemsIndexed(timedLines) { index, line ->
                                LyricLineView(
                                    line = line,
                                    isActive = index == activeLine,
                                    isSung = index < activeLine,
                                    isNext = index > activeLine && line.words.isNotEmpty() &&
                                        (activeLine + 1 until index).all { timedLines[it].words.isEmpty() },
                                    translation = translations[line.text],
                                    distance = if (activeLine < 0) index + 1 else abs(index - activeLine),
                                    style = lyricStyle,
                                    positionProvider = { smoothPosition.longValue },
                                    onClick = {
                                        manualScrollPauseUntil = 0L
                                        // Сразу переносим свою позицию (не ждём ответа плеера), чтобы строка загорелась без задержки.
                                        smoothPosition.longValue = line.startMs
                                        controller?.seekTo(line.startMs)
                                    }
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
                // sharedElement стоит первым в цепочке, размеры идут после него: так обложка плавно меняет размер при полёте.
                val coverShared = with(sharedScope) {
                    Modifier.sharedElement(
                        rememberSharedContentState(key = CoverSharedKey),
                        animatedVisibilityScope = visibilityScope
                    )
                }
                AlbumArt(
                    uri = snapshot.artworkUri ?: track?.artworkUri,
                    modifier = coverShared.fillMaxWidth(0.82f).aspectRatio(1f),
                    shape = CoverMorphShape
                )
                Spacer(Modifier.height(28.dp))
            }

            // Пока открыта панель настроек лирики, она занимает место плеера (название, ползунок, кнопки),
            // а лирика остаётся над ней и меняется у тебя на глазах. Обмен идёт плавно: блоки сворачиваются и разворачиваются.
            AnimatedVisibility(
                visible = !(showLyrics && stylePanelOpen),
                enter = fadeIn(tween(durationMillis = 220, delayMillis = 120)) +
                    expandVertically(animationSpec = tween(durationMillis = 320, easing = LunaEaseOut)),
                exit = fadeOut(tween(durationMillis = 120)) +
                    shrinkVertically(animationSpec = tween(durationMillis = 280, easing = LunaEaseIn))
            ) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(snapshot.title, color = MainText, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(7.dp))
                    Text(snapshot.artist, color = MutedText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

                    Spacer(Modifier.height(24.dp))
                    // Волнистый сик-бар: пройденная часть бежит волной, пока играет трек, на паузе волна выпрямляется.
                    WavySeekBar(
                        positionMs = snapshot.positionMs,
                        durationMs = duration,
                        isPlaying = snapshot.isPlaying,
                        onDrag = { positionMs ->
                            dragging = true
                            sliderPosition = positionMs.toFloat()
                        },
                        onSeek = { positionMs ->
                            controller?.seekTo(positionMs)
                            dragging = false
                        }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(if (dragging) sliderPosition.toLong() else snapshot.positionMs), color = MutedText, fontSize = 11.sp)
                        Text(formatTime(snapshot.durationMs), color = MutedText, fontSize = 11.sp)
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        SpringIconButton(onClick = { controller?.shuffleModeEnabled = !(controller?.shuffleModeEnabled ?: false) }) {
                            Icon(Icons.Filled.Shuffle, contentDescription = "Перемешать", tint = if (snapshot.shuffleEnabled) Accent else MutedText, modifier = Modifier.size(22.dp))
                        }
                        SpringIconButton(onClick = { controller?.seekToPreviousMediaItem() }, modifier = Modifier.size(54.dp)) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Предыдущий трек", tint = MainText, modifier = Modifier.size(36.dp))
                        }
                        SpringIconButton(
                            onClick = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .background(Accent)
                        ) {
                            PlayPauseMorph(isPlaying = snapshot.isPlaying, tint = Background, modifier = Modifier.size(28.dp))
                        }
                        SpringIconButton(onClick = { controller?.seekToNextMediaItem() }, modifier = Modifier.size(54.dp)) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Следующий трек", tint = MainText, modifier = Modifier.size(36.dp))
                        }
                        SpringIconButton(onClick = {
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
                }
            }
            AnimatedVisibility(
                visible = showLyrics && stylePanelOpen,
                enter = slideInVertically(animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)) { it / 4 } +
                    fadeIn(tween(durationMillis = 220, delayMillis = 100)) +
                    expandVertically(animationSpec = tween(durationMillis = 320, easing = LunaEaseOut)),
                exit = slideOutVertically(animationSpec = tween(durationMillis = 240, easing = LunaEaseIn)) { it / 4 } +
                    fadeOut(tween(durationMillis = 140)) +
                    shrinkVertically(animationSpec = tween(durationMillis = 280, easing = LunaEaseIn))
            ) {
                LyricStylePanel(
                    style = lyricStyle,
                    onStyleChange = {
                        lyricStyle = it
                        preferences.lyricStyle = it
                    },
                    onReset = {
                        lyricStyle = LyricStyle()
                        preferences.lyricStyle = LyricStyle()
                    },
                    onClose = { stylePanelOpen = false }
                )
            }

            if (showLyrics) {
                Spacer(Modifier.height(12.dp))
            } else {
                Spacer(Modifier.weight(0.7f))
            }
        }
        ColorWheelOverlay(
            open = showLyrics && colorWheelOpen,
            anchor = dotCenter - overlayOrigin,
            colorArgb = lyricStyle.colorArgb,
            onColorChange = {
                val updated = lyricStyle.copy(colorArgb = it).coerced()
                lyricStyle = updated
                preferences.lyricStyle = updated
            },
            onClose = { colorWheelOpen = false }
        )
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
