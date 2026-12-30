@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun EqualizerScreen(audioSessionId: Int, onBack: () -> Unit) {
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
    }
}
