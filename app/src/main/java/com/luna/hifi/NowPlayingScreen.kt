@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

@Composable
internal fun NowPlayingScreen(
    snapshot: PlayerSnapshot,
    track: AudioTrack?,
    controller: MediaController?,
    audioSessionId: Int,
    context: Context,
    formatInfo: AudioFormatInfo,
    onBack: () -> Unit,
    sharedScope: SharedTransitionScope,
    visibilityScope: AnimatedVisibilityScope
) {
    var showEqualizer by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    // Оформление лирики (панель «Aa») запоминается на телефоне и применяется ко всем трекам.
    val preferences = remember { AppPreferences(context) }
    var lyricStyle by remember { mutableStateOf(preferences.lyricStyle) }
    // Вторая страница на месте обложки — «Звук под микроскопом»; отключается вместе с Audio Lab в настройках.
    val soundPage = preferences.audioLabEnabled
    val pagerState = rememberPagerState(pageCount = { if (soundPage) 2 else 1 })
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

                // Постоянной подписи над текстом нет: строка появляется, только пока перевод грузится или если не вышел.
                translationStatus?.let {
                    Text(it, color = MutedText, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(6.dp))
                }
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
                                    translation = translations[line.text],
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
                            // Подписи переводчика требуют правила Google. В конце списка она не занимает экран.
                            if (translations.isNotEmpty()) {
                                item {
                                    Text("перевод Google", color = MutedText, fontSize = 10.sp, modifier = Modifier.padding(top = 14.dp))
                                }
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
                // Листается только место обложки: название, ползунок и кнопки стоят на месте.
                HorizontalPager(
                    state = pagerState,
                    // Пейджер шире колонки на её поля (по 24 dp), чтобы страницы уезжали за край экрана, а не обрезались.
                    modifier = Modifier.layout { measurable, constraints ->
                        val extra = 24.dp.roundToPx()
                        val height = minOf((constraints.maxWidth * 0.82f).roundToInt(), constraints.maxHeight)
                        val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth + extra * 2, height))
                        layout(constraints.maxWidth, height) { placeable.place(-extra, 0) }
                    }
                ) { page ->
                    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                        if (page == 0) {
                            AlbumArt(
                                uri = snapshot.artworkUri ?: track?.artworkUri,
                                modifier = coverShared.fillMaxWidth(0.82f).aspectRatio(1f),
                                shape = CoverMorphShape
                            )
                        } else {
                            SoundPage(formatInfo)
                        }
                    }
                }
                if (soundPage) {
                    Spacer(Modifier.height(11.dp))
                    PageDots(pagerState)
                    Spacer(Modifier.height(12.dp))
                } else {
                    Spacer(Modifier.height(28.dp))
                }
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
