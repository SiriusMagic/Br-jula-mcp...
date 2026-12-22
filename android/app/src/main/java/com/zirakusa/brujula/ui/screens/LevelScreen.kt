package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Tilt
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import androidx.compose.ui.platform.LocalLocale
import java.util.Locale

/**
 * The second page (swipe left from the compass): a bubble level. Lying down it is round (the bubble floats to the higher
 * side, the cross shows level); held upright on an edge it becomes a straight tube. Green when level within 1.5°.
 */
@Composable fun LevelScreen(state: CompassState) {
    val t = state.tilt
    val locale = LocalLocale.current.platformLocale
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
        Text(stringResource(R.string.level_title), fontFamily = CompassFonts.Label, fontSize = 22.sp, color = CompassColors.Text)
        if (t == null) {
            Text(stringResource(if (state.hasLevel) R.string.level_waiting else R.string.no_accelerometer), color = CompassColors.Muted,
                fontSize = 15.sp, textAlign = TextAlign.Center)
            return@Column
        }
        val color = if (t.level) CompassColors.Guide else CompassColors.Accent
        val mod = Modifier.fillMaxWidth().widthIn(max = 420.dp)
        if (t.upright) Tube(t, color, mod.aspectRatio(5f)) else Round(t, color, mod.aspectRatio(1f).padding(12.dp))
        Readings(t)
        Text(if (t.level) stringResource(R.string.level_ok_short) else stringResource(R.string.level_tilted_short, t.error.roundToOne(locale)),
            color = if (t.level) CompassColors.Guide else CompassColors.Muted, fontSize = 18.sp, fontFamily = CompassFonts.Label)
        Text(stringResource(if (t.upright) R.string.level_upright_hint else R.string.level_flat_hint), color = CompassColors.Muted,
            fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable private fun Round(t: Tilt, color: Color, modifier: Modifier) {
    val line = CompassColors.Tick
    val card = CompassColors.Card
    Canvas(modifier) {
        val r = size.minDimension / 2
        val dot = r * 0.16f
        drawCircle(card, r)
        drawCircle(line, r, style = Stroke(2.dp.toPx()))
        drawCircle(line, r * 0.5f, style = Stroke(1.dp.toPx()))
        drawCircle(line, dot * 1.2f, style = Stroke(1.5.dp.toPx()))
        drawLine(line, Offset(center.x - r, center.y), Offset(center.x + r, center.y), 1.dp.toPx())
        drawLine(line, Offset(center.x, center.y - r), Offset(center.x, center.y + r), 1.dp.toPx())
        val (bx, by) = t.bubble
        val at = Offset(center.x + bx * (r - dot), center.y + by * (r - dot))
        drawCircle(color.copy(alpha = 0.35f), dot, at)
        drawCircle(color, dot, at, style = Stroke(3.dp.toPx()))
    }
}

@Composable private fun Tube(t: Tilt, color: Color, modifier: Modifier) {
    val line = CompassColors.Tick
    val card = CompassColors.Card
    Canvas(modifier) {
        val h = size.height
        val radius = CornerRadius(h / 2, h / 2)
        drawRoundRect(card, cornerRadius = radius)
        drawRoundRect(line, cornerRadius = radius, style = Stroke(2.dp.toPx()))
        val dotW = h * 1.1f
        listOf(-1f, 1f).forEach { s -> val x = center.x + s * dotW * 0.6f; drawLine(line, Offset(x, 0f), Offset(x, h), 1.5.dp.toPx()) }
        val cx = center.x + t.bar * (size.width / 2 - dotW / 2 - h * 0.1f)
        val top = Offset(cx - dotW / 2, h * 0.18f)
        val sz = Size(dotW, h * 0.64f)
        drawRoundRect(color.copy(alpha = 0.35f), top, sz, CornerRadius(h, h))
        drawRoundRect(color, top, sz, CornerRadius(h, h), style = Stroke(3.dp.toPx()))
    }
}

/** Upright: the edge's angle. Flat: the two axes (X right edge up, Y top edge up). */
@Composable private fun Readings(t: Tilt) = Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
    if (t.upright) Reading(stringResource(R.string.level_edge), t.edge)
    else { Reading("X", t.roll); Reading("Y", t.pitch) }
}

@Composable private fun Reading(label: String, degrees: Float) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, color = CompassColors.Muted, fontSize = 13.sp, fontFamily = CompassFonts.Label)
    Text("${degrees.roundToOne(LocalLocale.current.platformLocale)}°", color = CompassColors.Text, fontSize = 34.sp, fontFamily = CompassFonts.Mono)
}

private fun Float.roundToOne(locale: Locale) = String.format(locale, "%.1f", this)
