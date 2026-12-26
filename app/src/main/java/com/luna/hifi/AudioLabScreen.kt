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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sqrt

private val LabBg: Color get() = LunaPalette.background
private val LabPanel: Color get() = LunaPalette.panel
private val LabAccent = LunaAccent
private val LabMuted = Color(0xFF929BA8)

/**
 * true: спектр рисуется облаком точек (SpectrumDots, число точек в SPECTRUM_DOT_COUNT).
 * false: прежние столбики. Если облако тормозит, сначала уменьши SPECTRUM_DOT_COUNT, а если не помогло, поставь false.
 */
private const val SPECTRUM_AS_DOTS = true

@Composable
fun AudioLabScreen(audioSessionId: Int, formatInfo: AudioFormatInfo) {
    val context = LocalContext.current
    var visualizerAllowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val spectrumPrefs = remember { AppPreferences(context) }
    var showSpectrum by remember { mutableStateOf(spectrumPrefs.spectrumEnabled) }
    var spectrumAvailable by remember { mutableStateOf(false) }
    // bars: то, что рисуется (сглаживается каждый кадр); targetBars: последняя порция из анализатора
    var bars by remember { mutableStateOf(List(SPECTRUM_BARS) { 0.04f }) }
    val targetBars = remember { FloatArray(SPECTRUM_BARS) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { visualizerAllowed = it }

    val equalizer = remember(audioSessionId) { LunaEqualizer.obtain(context, audioSessionId) }

    DisposableEffect(audioSessionId, visualizerAllowed, showSpectrum) {
        if (audioSessionId > 0 && visualizerAllowed && showSpectrum) {
            var allocated: Visualizer? = null
            val callbackActive = AtomicBoolean(true)
            val mainHandler = Handler(Looper.getMainLooper())
            val analyzer = SpectrumAnalyzer(SPECTRUM_BARS)
            val attempt = runCatching {
                Visualizer(audioSessionId).also { effect ->
                    allocated = effect
                    effect.captureSize = Visualizer.getCaptureSizeRange()[1]
                    effect.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
                    val listenerStatus = effect.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(visualizer: Visualizer, waveform: ByteArray, samplingRate: Int) = Unit
                        override fun onFftDataCapture(visualizer: Visualizer, fft: ByteArray, samplingRate: Int) {
                            val latest = analyzer.process(fft, samplingRate)
                            mainHandler.post {
                                if (callbackActive.get()) latest.copyInto(targetBars)
                            }
                        }
                    }, Visualizer.getMaxCaptureRate().coerceAtLeast(4_000), false, true)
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
            targetBars.fill(0f)
            bars = List(SPECTRUM_BARS) { 0.04f }
            onDispose { }
        }
    }

    // Плавная отрисовка на каждом кадре: быстро вверх (атака), медленно вниз (спад).
    LaunchedEffect(spectrumAvailable) {
        if (!spectrumAvailable) return@LaunchedEffect
        val current = FloatArray(SPECTRUM_BARS)
        var lastNanos = 0L
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
            lastNanos = now
            val attack = 1f - exp(-dt / 0.035f)
            val release = 1f - exp(-dt / 0.22f)
            for (i in current.indices) {
                val target = targetBars[i]
                current[i] += (target - current[i]) * (if (target > current[i]) attack else release)
            }
            bars = current.toList()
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

        // Без рамки и поверх соседей, чтобы точки облака свободно разлетались.
        Column(Modifier.fillMaxWidth().zIndex(1f).padding(vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("СПЕКТР", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("Анализ текущего аудиосеанса", color = LabMuted, fontSize = 10.sp)
                }
                Switch(checked = showSpectrum, onCheckedChange = { showSpectrum = it; spectrumPrefs.spectrumEnabled = it })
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
                    else -> if (SPECTRUM_AS_DOTS) {
                        // Облако точек (см. SpectrumDots.kt). Лямбда читает bars только при рисовании.
                        SpectrumDots(
                            levels = { bars },
                            modifier = Modifier.fillMaxWidth().height(360.dp)
                        )
                    } else {
                        // Прежние столбики: запасной вариант, включается флагом SPECTRUM_AS_DOTS = false.
                        Canvas(Modifier.fillMaxWidth().height(132.dp).padding(top = 12.dp)) {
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

private const val SPECTRUM_BARS = 32

/**
 * Превращает «сырые» данные Visualizer.getFft в 32 полосы 45 Гц..16 кГц на логарифмической шкале.
 * Что исправлено относительно старой версии:
 *  - полосы считаются по реальным частотам (через sampleRate), а не по номерам бинов, поэтому нижние
 *    полосы больше не повторяют одни и те же 1-3 бина (из-за этого слева был плоский «холм»);
 *  - внутри полосы берётся средняя мощность, а не максимум: максимум по десяткам бинов шума
 *    давал постоянно высокие правые столбики;
 *  - у каждой полосы свой «пол» шума (адаптивный минимум), он вычитается, поэтому тишина и
 *    8-битный шум Visualizer не рисуются как сигнал;
 *  - лёгкий наклон +3 дБ/октаву от 200 Гц, иначе басы забивают всё остальное.
 */
private class SpectrumAnalyzer(private val count: Int) {
    private val floorDb = FloatArray(count) { Float.NaN }
    private var peakDb = -100f

    fun process(fft: ByteArray, samplingRateMilliHz: Int): FloatArray {
        val result = FloatArray(count)
        if (fft.size < 8) return result
        val bins = fft.size / 2
        val sampleRate = (samplingRateMilliHz / 1000f).takeIf { it >= 8_000f } ?: 44_100f
        val binHz = sampleRate / fft.size

        // Уровень каждого бина в дБ относительно полной шкалы 8 бит. Бины 0 (DC и Найквист) пропускаем.
        val db = FloatArray(bins) { -90f }
        for (k in 1 until bins) {
            val re = fft[2 * k].toInt()
            val im = fft[2 * k + 1].toInt()
            val magnitude = sqrt((re * re + im * im).toFloat()).coerceAtLeast(0.5f)
            db[k] = 20f * log10(magnitude / 128f)
        }

        val fMin = 45f
        val fMax = minOf(16_000f, sampleRate / 2f * 0.95f)
        val band = FloatArray(count)
        for (i in 0 until count) {
            val f0 = fMin * (fMax / fMin).pow(i.toFloat() / count)
            val f1 = fMin * (fMax / fMin).pow((i + 1).toFloat() / count)
            val p0 = f0 / binHz
            val p1 = f1 / binHz
            var value: Float
            if (p1 - p0 < 1f) {
                // полоса уже одного бина: линейная интерполяция между соседними бинами
                val center = (p0 + p1) / 2f
                val lo = center.toInt().coerceIn(1, bins - 2)
                val frac = (center - lo).coerceIn(0f, 1f)
                value = db[lo] * (1f - frac) + db[lo + 1] * frac
            } else {
                // широкая полоса: средняя мощность по всем бинам внутри
                val a = ceil(p0).toInt().coerceIn(1, bins - 1)
                val b = floor(p1).toInt().coerceIn(a, bins - 1)
                var power = 0f
                for (k in a..b) power += 10f.pow(db[k] / 10f)
                value = 10f * log10(power / (b - a + 1))
            }
            val centerHz = sqrt(f0 * f1)
            value += (3f * log2(centerHz / 200f)).coerceAtLeast(0f)
            band[i] = value
        }

        // Общий потолок медленно опускается, чтобы громкость трека не «залипала» на максимуме.
        peakDb = maxOf(band.max(), peakDb - 0.3f)
        for (i in 0 until count) {
            val v = band[i]
            val floor = floorDb[i]
            // пол мгновенно уходит вниз к шуму и очень медленно ползёт вверх
            floorDb[i] = if (floor.isNaN() || v < floor) v else floor + 0.03f
            val range = (peakDb - floorDb[i]).coerceAtLeast(14f)
            result[i] = ((v - floorDb[i] - 3f) / range).coerceIn(0f, 1f).pow(1.2f)
        }
        return result
    }
}

