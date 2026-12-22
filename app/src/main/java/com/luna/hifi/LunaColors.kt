package com.luna.hifi

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Единый акцентный цвет LUNA (лайм). Раньше он был вписан отдельно в четырёх файлах,
 * теперь все экраны берут его отсюда: поменяешь здесь, и поменяется везде.
 * (Иконка приложения и android:colorAccent живут в XML, там тот же цвет, см. res/.)
 */
internal val LunaAccent = Color(0xFFB8F045)

/**
 * Цвета фона и панелей. В режиме AMOLED фон чисто чёрный (#000000): на таком цвете пиксели AMOLED-экрана
 * выключены совсем. Панели почти чёрные, чтобы интерфейс не слился в одно пятно.
 *
 * [amoled] это состояние Compose: все экраны, которые читают эти цвета, перерисуются сразу после переключения.
 * Значение сохраняет AppPreferences.amoledBlack.
 */
object LunaPalette {
    var amoled by mutableStateOf(false)

    val background: Color get() = if (amoled) Color.Black else Color(0xFF090B10)
    val panel: Color get() = if (amoled) Color(0xFF0B0D11) else Color(0xFF151A22)
    val panelLight: Color get() = if (amoled) Color(0xFF171B22) else Color(0xFF202733)
    /** Капсула мини-плеера. */
    val capsule: Color get() = if (amoled) Color(0xFF0B0D11) else Color(0xFF1A1F2B)
    /** Выезжающие панели (оформление лирики, выбор цвета). */
    val sheet: Color get() = if (amoled) Color(0xFF0B0D11) else Color(0xFF10141B)
    val chip: Color get() = if (amoled) Color(0xFF171B22) else Color(0xFF1C2330)
}
