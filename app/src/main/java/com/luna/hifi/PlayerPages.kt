package com.luna.hifi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Две лаймовые точки под обложкой. Яркая «капля» перетекает между ними вслед за пальцем. */
@Composable
internal fun PageDots(pagerState: PagerState, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 17.dp, height = 5.dp)) {
        // 0 — обложка, 1 — звук; пока палец тянет страницу, значение дробное.
        val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
        val dot = size.height
        val step = size.width - dot
        val radius = CornerRadius(dot / 2f, dot / 2f)
        for (page in 0..1) {
            drawRoundRect(Accent.copy(alpha = 0.18f), Offset(step * page, 0f), Size(dot, dot), radius)
        }
        // Капля сначала вытягивается к соседней точке, потом подбирает хвост.
        val head = step * (position * 2f).coerceAtMost(1f)
        val tail = step * (position * 2f - 1f).coerceAtLeast(0f)
        drawRoundRect(Accent.copy(alpha = 0.55f), Offset(tail, 0f), Size(head - tail + dot, dot), radius)
    }
}

/** «Звук под микроскопом»: что именно декодер получил из файла. */
@Composable
internal fun SoundPage(formatInfo: AudioFormatInfo, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Звук под микроскопом", color = MainText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .background(Panel.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Text("ПОТОК ДЕКОДЕРА", color = MutedText, fontSize = 10.sp, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(10.dp))
            SoundRow("Формат", formatInfo.mimeType)
            SoundRow("Кодек", formatInfo.codecs)
            SoundRow("Частота дискретизации", formatInfo.sampleRateLabel)
            SoundRow("Каналы", formatInfo.channelsLabel)
            SoundRow("Битрейт", formatInfo.bitrateLabel)
        }
    }
}

@Composable
private fun SoundRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MutedText, fontSize = 12.sp)
        Text(value, color = MainText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
