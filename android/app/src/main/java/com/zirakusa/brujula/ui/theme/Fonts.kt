package com.zirakusa.brujula.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.zirakusa.brujula.R

/**
 * Letras de Brújula, dentro de la app (sin internet; licencias en `assets/licenses`): Inter 600 para encabezados y
 * etiquetas, JetBrains Mono 500 para valores y medidas (cifras del mismo ancho: no bailan al cambiar).
 */
object CompassFonts {
    val Label = FontFamily(Font(R.font.inter_semibold, FontWeight.SemiBold))
    val Mono = FontFamily(Font(R.font.jetbrains_mono_medium, FontWeight.Medium))
}
