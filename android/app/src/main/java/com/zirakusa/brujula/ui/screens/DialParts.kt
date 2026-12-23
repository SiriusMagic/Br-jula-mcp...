package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Barometer
import com.zirakusa.brujula.data.Deviation
import com.zirakusa.brujula.data.Directions
import com.zirakusa.brujula.data.Eye
import com.zirakusa.brujula.data.Pose
import com.zirakusa.brujula.data.Vec3
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import androidx.compose.ui.platform.LocalLocale
import kotlin.math.roundToInt

/** The big reading: «288°» and the short point («ONO») in the accent, with the full name («Oestenoroeste») below. */
@Composable fun BigReadout(state: CompassState, big: TextUnit, align: Alignment.Horizontal) {
    if (!state.hasCompass) {
        Text(stringResource(R.string.no_compass), fontSize = 18.sp, color = CompassColors.Muted, fontFamily = CompassFonts.Label); return
    }
    // Worked out from the heading but only recomposed when the whole degree or the name changes.
    val whole by remember(state) { derivedStateOf { state.shownHeading.roundToInt() % 360 } }
    val i by remember(state) { derivedStateOf { Directions.index16(state.shownHeading, state.points) } }
    Column(horizontalAlignment = align) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (state.hasReading) "$whole°" else "—", fontSize = big,
                fontFamily = CompassFonts.Mono, color = CompassColors.Text, maxLines = 1)
            if (state.hasReading) Text(stringArrayResource(R.array.directions_short_16)[i], Modifier.padding(bottom = 6.dp),
                fontSize = big * 0.5f, fontFamily = CompassFonts.Label, color = CompassColors.Accent, maxLines = 1)
        }
        Text(if (state.hasReading) stringArrayResource(R.array.directions_16)[i] else "—", fontSize = 17.sp,
            fontFamily = CompassFonts.Label, color = CompassColors.Muted, maxLines = 1)
    }
}

/** The colour of the deviation: green while on course, the accent once the phone has turned away. */
fun deviationColor(side: Deviation.Side): Color = if (side == Deviation.Side.ON_COURSE) CompassColors.Guide else CompassColors.Accent

/** The dial as a square of [side]: a touch anywhere on it locks the heading (and frees it again). */
@Composable fun LockableDial(state: CompassState, side: Dp) {
    val letters = listOf(stringResource(R.string.letter_n), stringResource(R.string.letter_e),
        stringResource(R.string.letter_s), stringResource(R.string.letter_w))
    val label = stringResource(if (state.locked == null) R.string.lock_action else R.string.unlock_action)
    Box(Modifier.size(side).clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = label,
        enabled = state.hasReading) { state.toggleLock() }, contentAlignment = Alignment.Center) {
        Dial({ state.drawnShown }, letters, Modifier.fillMaxSize(), target = state.toTarget?.second, sun = state.sun,
            locked = state.lockedShown, arc = { deviationColor(Deviation(it).side) })
        MiniSlab(state, Modifier.size(side * 0.42f))
    }
}

/** In the middle of the dial, the white object of «Alineación» leaning with the phone; its arrow is green when flat. */
@Composable private fun MiniSlab(state: CompassState, modifier: Modifier) {
    val eye = remember { Eye(elevation = 58.0, focus = Vec3(0.0, 0.0, 0.0)) }
    if (state.guidance == null) return
    Canvas(modifier) {
        val tilt = state.drawnTilt ?: return@Canvas
        val stage = Stage(eye, center, size.minDimension * 0.74f)
        slab(stage, Pose.of(tilt), 0.0, if (tilt.fromFlat <= com.zirakusa.brujula.data.Alignment.FLAT) CompassColors.Guide else CompassColors.Pending, CompassColors.Shade, detail = false)
    }
}

/** Under the dial: the lock (or how to set it) and the card of «Alineación». */
@Composable fun DialFooter(state: CompassState, onAlign: () -> Unit, align: TextAlign = TextAlign.Center) = Column(Modifier.fillMaxWidth()) {
    // Whole degrees and side: the text only recomposes when one of them changes.
    val d by remember(state) { derivedStateOf { state.deviation?.let { it.side to it.whole } } }
    val lock = state.lockedShown
    val now = d
    if (now != null && lock != null) {
        val (side, whole) = now
        val off = when (side) {
            Deviation.Side.ON_COURSE -> stringResource(R.string.lock_on_course)
            Deviation.Side.RIGHT -> stringResource(R.string.lock_right, whole)
            Deviation.Side.LEFT -> stringResource(R.string.lock_left, whole)
        }
        Text(off, Modifier.fillMaxWidth(), color = deviationColor(side), fontSize = 18.sp, fontFamily = CompassFonts.Label, textAlign = align)
        Text(stringResource(R.string.lock_line, lock.roundToInt() % 360), Modifier.fillMaxWidth(), color = CompassColors.Muted,
            fontSize = 13.sp, textAlign = align)
    } else if (state.hasReading) {
        Text(stringResource(R.string.lock_hint), Modifier.fillMaxWidth(), color = CompassColors.Muted, fontSize = 13.sp, textAlign = align)
    }
    ToolCards(state, onAlign, Modifier.padding(top = 8.dp))
}

/** «Presión 1013,2 hPa» and the altitude estimated from it, or plainly that this phone has no barometer. */
@Composable fun PressureLine(state: CompassState, modifier: Modifier = Modifier) {
    val hpa = state.pressure
    val text = when {
        !state.hasBarometer -> stringResource(R.string.pressure_none)
        hpa == null -> stringResource(R.string.pressure_waiting)
        else -> stringResource(R.string.pressure_line, String.format(LocalLocale.current.platformLocale, "%.1f", hpa),
            Barometer.altitude(hpa).roundToInt())
    }
    Column(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.pressure_label), fontFamily = CompassFonts.Label, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.8.sp,
            color = CompassColors.Muted)
        Text(text, fontFamily = if (hpa != null && state.hasBarometer) CompassFonts.Mono else CompassFonts.Label,
            fontSize = if (hpa != null && state.hasBarometer) 15.sp else 13.sp, color = if (state.hasBarometer) CompassColors.Text else CompassColors.Muted)
        if (hpa != null && state.hasBarometer) Text(stringResource(R.string.pressure_hint), fontSize = 11.sp, lineHeight = 14.sp, color = CompassColors.Muted)
    }
}
