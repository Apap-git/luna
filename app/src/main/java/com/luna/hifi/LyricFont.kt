package com.luna.hifi

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/** Manrope (OFL): у него жирность растёт строго по порядку, в отличие от системного шрифта на части телефонов. */
@OptIn(ExperimentalTextApi::class)
val LyricFont = FontFamily(
    (3..8).map { step ->
        Font(
            resId = R.font.manrope,
            weight = FontWeight(step * 100),
            variationSettings = FontVariation.Settings(FontVariation.weight(step * 100))
        )
    }
)
