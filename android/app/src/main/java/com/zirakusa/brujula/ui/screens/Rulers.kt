package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.data.Scales
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * Regla horizontal de rumbo, abajo: de 0° a 360° con una marca cada 5°, larga y con número cada 30° (cada 60° si no
 * caben); el indicador del acento marca hacia dónde apunta el teléfono y, si hay un «Ir a», una marca verde su rumbo.
 */
@Composable fun HeadingRuler(heading: () -> Float?, target: Float?, description: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontFamily = CompassFonts.Mono, fontSize = 11.sp)
    val marks = remember { Scales.heading() }
    val muted = CompassColors.Muted
    val tick = CompassColors.Tick
    val accent = CompassColors.Accent
    val goal = CompassColors.Goal
    Canvas(modifier.semantics { contentDescription = description }) {
        val pad = 18.dp.toPx()
        val width = size.width - 2 * pad
        val step = Scales.headingLabelStep(width / density)
        val base = size.height * 0.55f
        fun x(deg: Float) = pad + width * deg / 360f
        marks.forEach { m ->
            val long = m.major; val mid = m.value % 10 == 0
            val top = base - (if (long) 18 else if (mid) 12 else 7).dp.toPx()
            drawLine(if (long) muted else tick, Offset(x(m.value.toFloat()), top), Offset(x(m.value.toFloat()), base),
                strokeWidth = (if (long) 1.6f else 1f).dp.toPx(), cap = StrokeCap.Round)
            if (m.value % step == 0) {
                val layout = measurer.measure("${m.value}°", style)
                drawText(layout, muted, Offset(x(m.value.toFloat()) - layout.size.width / 2f, base + 5.dp.toPx()))
            }
        }
        target?.let { t -> drawLine(goal, Offset(x(Scales.headingFraction(t) * 360f), base - 16.dp.toPx()),
            Offset(x(Scales.headingFraction(t) * 360f), base), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round) }
        heading()?.let { h ->
            val at = x(Scales.headingFraction(h) * 360f)
            drawLine(accent, Offset(at, base - 24.dp.toPx()), Offset(at, base + 2.dp.toPx()), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/**
 * Regla vertical graduada de altitud, a la derecha: una marca cada 2 m, larga y con número cada 10 m; se desplaza para
 * que la altitud actual quede a media altura, donde está el indicador del acento. Sin altitud (aún sin GPS), solo marcas.
 */
@Composable fun AltitudeRuler(altitude: Double?, description: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontFamily = CompassFonts.Mono, fontSize = 10.sp)
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val muted = CompassColors.Muted
    val tick = CompassColors.Tick
    val accent = CompassColors.Accent
    Canvas(modifier.semantics { contentDescription = description }) {
        val span = 60
        val center = altitude ?: 0.0
        val right = size.width
        val edge = 6.dp.toPx()
        Scales.altitude(center, span).forEach { m ->
            val y = size.height * Scales.altitudeFraction(m.value, center, span)
            if (y < edge || y > size.height - edge) return@forEach
            val len = (if (m.major) 16 else 8).dp.toPx()
            drawLine(if (m.major) muted else tick, Offset(right - len, y), Offset(right, y),
                strokeWidth = (if (m.major) 1.6f else 1f).dp.toPx(), cap = StrokeCap.Round)
            if (m.major && altitude != null) {
                val layout = measurer.measure(numbers.format(m.value), style)
                drawText(layout, muted, Offset(right - 20.dp.toPx() - layout.size.width, y - layout.size.height / 2f))
            }
        }
        if (altitude != null) {
            val y = size.height / 2
            val tip = right - 18.dp.toPx(); val half = 6.dp.toPx()
            drawLine(accent, Offset(tip, y), Offset(right, y), strokeWidth = 2.5f.dp.toPx(), cap = StrokeCap.Round)
            drawPath(Path().apply { moveTo(tip, y); lineTo(tip - half * 1.6f, y - half); lineTo(tip - half * 1.6f, y + half); close() }, accent)
        }
    }
}

/** «2.817» con el separador de miles del idioma del teléfono. */
fun altitudeText(metres: Double): String = NumberFormat.getIntegerInstance().format(metres.roundToInt())

