package com.luna.hifi

import android.Manifest
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

private val LabBg = Color(0xFF090B10)
private val LabPanel = Color(0xFF151A22)
private val LabAccent = Color(0xFFC7F36B)
private val LabMuted = Color(0xFF929BA8)

@Composable
fun AudioLabScreen(audioSessionId: Int, formatInfo: AudioFormatInfo) {
    val context = LocalContext.current
    var visualizerAllowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var showSpectrum by remember { mutableStateOf(true) }
    var spectrumAvailable by remember { mutableStateOf(false) }
    var bars by remember { mutableStateOf(List(40) { 0.06f }) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { visualizerAllowed = it }

    val equalizer = remember(audioSessionId) { LunaEqualizer.obtain(context, audioSessionId) }

    DisposableEffect(audioSessionId, visualizerAllowed, showSpectrum) {
        if (audioSessionId > 0 && visualizerAllowed && showSpectrum) {
            var allocated: Visualizer? = null
            val callbackActive = AtomicBoolean(true)
            val mainHandler = Handler(Looper.getMainLooper())
            val attempt = runCatching {
                Visualizer(audioSessionId).also { effect ->
                    allocated = effect
                    effect.captureSize = Visualizer.getCaptureSizeRange()[1]
                    effect.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
                    val listenerStatus = effect.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(visualizer: Visualizer, waveform: ByteArray, samplingRate: Int) = Unit
                        override fun onFftDataCapture(visualizer: Visualizer, fft: ByteArray, samplingRate: Int) {
                            val latestBars = fftToBars(fft, 40)
                            mainHandler.post {
                                if (callbackActive.get()) bars = latestBars
                            }
                        }
                    }, (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(4_000), false, true)
                    check(listenerStatus == Visualizer.SUCCESS) { "Visualizer callback setup failed" }
                    check(effect.setEnabled(true) == Visualizer.SUCCESS) { "Visualizer is not available" }
                }
            }
            val visualizer = attempt.getOrNull()
            if (visualizer == null) {
                callbackActive.set(false)
                runCatching { allocated?.setDataCaptureListener(null, 0, false, false) }
                runCatching { allocated?.release() }
            }
            spectrumAvailable = visualizer != null
            onDispose {
                callbackActive.set(false)
                runCatching { visualizer?.setDataCaptureListener(null, 0, false, false) }
                runCatching { visualizer?.release() }
            }
        } else {
            spectrumAvailable = false
            bars = List(40) { 0.04f }
            onDispose { }
        }
    }

    Column(
        Modifier.fillMaxSize().background(LabBg).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("AUDIO LAB", color = LabMuted, fontSize = 10.sp, letterSpacing = 2.sp)
        Text("Звук под микроскопом", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)

        Column(Modifier.fillMaxWidth().background(LabPanel, RoundedCornerShape(18.dp)).padding(14.dp)) {
            Text("ПОТОК ДЕКОДЕРА", color = LabMuted, fontSize = 10.sp, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(10.dp))
            InfoRow("Формат", formatInfo.mimeType)
            InfoRow("Кодек", formatInfo.codecs)
            InfoRow("Частота дискретизации", formatInfo.sampleRateLabel)
            InfoRow("Каналы", formatInfo.channelsLabel)
            InfoRow("Битрейт", formatInfo.bitrateLabel)
            Text("Это формат, полученный декодером из файла/потока. Он не подтверждает бит-perfect вывод: Android, Bluetooth, DSP и ЦАП могут изменить сигнал.", color = LabMuted, fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }

        Column(Modifier.fillMaxWidth().background(LabPanel, RoundedCornerShape(18.dp)).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("СПЕКТР", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("Анализ текущего аудиосеанса", color = LabMuted, fontSize = 10.sp)
                }
                Switch(checked = showSpectrum, onCheckedChange = { showSpectrum = it })
            }
            if (showSpectrum) {
                when {
                    audioSessionId <= 0 -> Text("Запусти трек, чтобы увидеть спектр.", color = LabMuted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 20.dp))
                    !visualizerAllowed -> {
                        Text("Для визуализации нужен доступ RECORD_AUDIO. Он используется Android Visualizer для захвата аудиосессии приложения, а не для записи микрофона.", color = LabMuted, fontSize = 11.sp, lineHeight = 15.sp)
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }, colors = ButtonDefaults.buttonColors(containerColor = LabAccent, contentColor = LabBg)) {
                            Text("Разрешить спектр")
                        }
                    }
                    !spectrumAvailable -> Text("Android Visualizer недоступен для этой аудиосессии на устройстве.", color = LabMuted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 18.dp))
                    else -> Canvas(Modifier.fillMaxWidth().height(132.dp).padding(top = 12.dp)) {
                        val gap = size.width * 0.006f
                        val barWidth = (size.width - gap * (bars.size - 1)) / bars.size
                        bars.forEachIndexed { index, magnitude ->
                            val height = size.height * magnitude.coerceIn(0.03f, 1f)
                            drawRoundRect(
                                color = LabAccent.copy(alpha = 0.45f + magnitude.coerceIn(0f, 1f) * 0.55f),
                                topLeft = androidx.compose.ui.geometry.Offset(index * (barWidth + gap), size.height - height),
                                size = androidx.compose.ui.geometry.Size(barWidth, height),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                            )
                        }
                    }
                }
            }
        }

        EqualizerPanel(equalizer)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = LabMuted, fontSize = 11.sp)
        Text(value, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EqualizerPanel(equalizer: Equalizer?) {
    val context = LocalContext.current
    val bandCount = remember(equalizer) { equalizer?.numberOfBands?.toInt() ?: 0 }
    val range = remember(equalizer) { equalizer?.bandLevelRange ?: shortArrayOf(-1500, 1500) }
    var levels by remember(equalizer) {
        mutableStateOf(List(bandCount) { band ->
            runCatching { equalizer?.getBandLevel(band.toShort())?.toFloat()?.div(100f) ?: 0f }.getOrDefault(0f)
        })
    }
    Column(Modifier.fillMaxWidth().background(LabPanel, RoundedCornerShape(18.dp)).padding(14.dp)) {
        Text("ЭКВАЛАЙЗЕР", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text("Системный эквалайзер текущей аудиосессии", color = LabMuted, fontSize = 10.sp, modifier = Modifier.padding(bottom = 8.dp))
        if (equalizer == null || bandCount == 0) {
            Text("Запусти музыку. Если эффект не поддерживается прошивкой, эквалайзер останется недоступен.", color = LabMuted, fontSize = 11.sp)
        } else {
            val minDb = range[0] / 100f
            val maxDb = range[1] / 100f
            for (band in 0 until bandCount) {
                val frequency = runCatching { equalizer.getCenterFreq(band.toShort()) / 1000 }.getOrDefault(0)
                val label = if (frequency >= 1000) "${"%.1f".format(frequency / 1000f)} kHz" else "$frequency Hz"
                val value = levels.getOrElse(band) { 0f }.coerceIn(minDb, maxDb)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = Color.White, fontSize = 10.sp, modifier = Modifier.width(56.dp))
                    Slider(
                        value = value,
                        onValueChange = { newValue ->
                            levels = levels.toMutableList().also { it[band] = newValue }
                            LunaEqualizer.setBand(context, band, (newValue * 100f).toInt().toShort())
                        },
                        valueRange = minDb..maxDb,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = LabAccent, activeTrackColor = LabAccent, inactiveTrackColor = Color(0xFF333B48))
                    )
                    Text("${if (value > 0) "+" else ""}${"%.1f".format(value)}", color = LabMuted, fontSize = 10.sp, modifier = Modifier.width(39.dp))
                }
            }
            Button(
                onClick = {
                    LunaEqualizer.reset(context)
                    levels = List(bandCount) { band ->
                        runCatching { equalizer.getBandLevel(band.toShort()).toFloat() / 100f }.getOrDefault(0f)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28313D), contentColor = Color.White)
            ) { Text("Сбросить EQ") }
        }
    }
}

private fun fftToBars(fft: ByteArray, count: Int): List<Float> {
    if (fft.size < 8) return List(count) { 0.04f }
    val bins = fft.size / 2
    return List(count) { bar ->
        val start = ((bins - 1).toDouble().pow(bar.toDouble() / count)).toInt().coerceIn(1, bins - 1)
        val end = ((bins - 1).toDouble().pow((bar + 1).toDouble() / count)).toInt().coerceIn(start + 1, bins)
        var peak = 0.0
        for (bin in start until end) {
            val real = fft[bin * 2].toInt()
            val imaginary = fft[bin * 2 + 1].toInt()
            peak = maxOf(peak, sqrt((real * real + imaginary * imaginary).toDouble()))
        }
        ((20.0 * log10(peak.coerceAtLeast(1.0) / 128.0) + 42.0) / 42.0).toFloat().coerceIn(0.035f, 1f)
    }
}

