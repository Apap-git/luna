@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Скорость пластинки: один оборот за 12 секунд. */
private const val VINYL_DEGREES_PER_SECOND = 30f

@Composable
internal fun MiniPlayer(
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
