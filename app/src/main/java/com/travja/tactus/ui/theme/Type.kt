package com.travja.tactus.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.travja.tactus.R

/** Outfit (SIL Open Font License), a variable font: one file, every weight. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Outfit = FontFamily(
    listOf(300, 400, 500, 600, 700, 800).map { w ->
        Font(R.font.outfit, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    }
)

private val base = Typography()

private fun TextStyle.outfit() = copy(fontFamily = Outfit)

val TactusTypography = Typography(
    displayLarge = base.displayLarge.outfit(),
    displayMedium = base.displayMedium.outfit(),
    displaySmall = base.displaySmall.outfit(),
    headlineLarge = base.headlineLarge.outfit(),
    headlineMedium = base.headlineMedium.outfit(),
    headlineSmall = base.headlineSmall.outfit(),
    titleLarge = base.titleLarge.outfit().copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.outfit().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.outfit(),
    bodyLarge = base.bodyLarge.outfit(),
    bodyMedium = base.bodyMedium.outfit(),
    bodySmall = base.bodySmall.outfit(),
    labelLarge = base.labelLarge.outfit().copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.outfit(),
    labelSmall = base.labelSmall.outfit(),
)
