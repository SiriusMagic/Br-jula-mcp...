package com.zirakusa.brujula.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Edge
import com.zirakusa.brujula.data.Guidance
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The second page (swipe left, or its card): «Alineación». The phone as a white object in 3D over the compass ring; it has
 * to fit the outline: flat and, with a heading locked, turned to it. The words say how much is left, and the degrees of
 * tilt stay in sight.
 */
@Composable fun AlignmentScreen(state: CompassState) {
    val guidance = state.guidance
    if (guidance == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(if (state.hasLevel) R.string.level_waiting else R.string.no_accelerometer), color = CompassColors.Muted,
                fontSize = 15.sp, textAlign = TextAlign.Center)
        }
        return
    }
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        AlignmentScene(state, Modifier.weight(1.1f).fillMaxHeight())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { Words(state, guidance) }
    } else BoxWithConstraints(Modifier.fillMaxSize()) {
        // On a short screen the words scroll and the object keeps its size.
        val short = maxHeight < 600.dp
        Column(Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.align_title), fontFamily = CompassFonts.Label, fontSize = 22.sp, color = CompassColors.Text)
            AlignmentScene(state, (if (short) Modifier.height(280.dp) else Modifier.weight(1f)).fillMaxWidth())
            Words(state, guidance)
        }
    }
}

@Composable private fun Words(state: CompassState, g: Guidance) {
    val color = if (g.aligned) CompassColors.Guide else CompassColors.Pending
    // The state is said aloud only when it changes; the degrees are there to be read, not repeated at every step.
    Row(Modifier.clip(CircleShape).background(CompassColors.Card).padding(horizontal = 14.dp, vertical = 7.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(color)
        Text(stringResource(if (g.aligned) R.string.align_ok else R.string.align_off), color = color, fontSize = 14.sp, fontFamily = CompassFonts.Label)
    }
    val steps = guidanceSteps(g)
    // Always as tall as its two lines, so the object does not jump when one goes away.
    Column(Modifier.fillMaxWidth().heightIn(min = 68.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(steps[0], color = CompassColors.Text, fontSize = 25.sp, lineHeight = 31.sp, fontFamily = CompassFonts.Label, textAlign = TextAlign.Center)
        steps.getOrNull(1)?.let { Text(it, Modifier.padding(top = 4.dp), color = CompassColors.Muted, fontSize = 17.sp, fontFamily = CompassFonts.Label, textAlign = TextAlign.Center) }
    }
    Readings(state)
    val lock = state.lockedShown
    if (state.hasReading) Text(if (lock == null) stringResource(R.string.lock_action) else stringResource(R.string.align_release, lock.roundToInt() % 360),
        Modifier.clip(CircleShape).background(CompassColors.Chip).clickable { state.toggleLock() }.heightIn(min = 48.dp).padding(horizontal = 22.dp, vertical = 13.dp),
        color = CompassColors.Text, fontSize = 16.sp, fontFamily = CompassFonts.Label)
    Text(stringResource(if (lock == null) R.string.align_hint_free else R.string.align_hint_locked), color = CompassColors.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
}

/** What to do, most important first: turn, then raise an edge; or that it fits. */
@Composable fun guidanceSteps(g: Guidance): List<String> {
    val turn = g.turn?.takeIf { g.needsTurn }?.let { stringResource(if (it > 0) R.string.align_turn_right else R.string.align_turn_left, abs(it).coerceAtMost(180)) }
    val tilt = if (!g.needsTilt) null else if (g.layFlat) stringResource(R.string.align_lay_flat) else stringResource(when (g.edge!!) {
        Edge.LEFT -> R.string.align_raise_left; Edge.RIGHT -> R.string.align_raise_right
        Edge.TOP -> R.string.align_raise_top; Edge.BOTTOM -> R.string.align_raise_bottom
    }, g.raise)
    return listOfNotNull(turn, tilt).ifEmpty { listOf(stringResource(when { !g.aligned -> R.string.align_almost; g.turn == null -> R.string.align_fits_flat; else -> R.string.align_fits })) }
}

/** The degrees: how much the top and the right edge are raised; on its edge, how far that edge is from level; and the heading. */
@Composable private fun Readings(state: CompassState) {
    val tenths by remember(state) { derivedStateOf { state.tilt?.let { t -> Triple(tenths(t.pitch), tenths(t.roll), if (t.upright) tenths(t.edge) else null) } } }
    val heading by remember(state) { derivedStateOf { if (state.hasReading) state.shownHeading.roundToInt() % 360 else null } }
    val locale = LocalLocale.current.platformLocale
    fun show(v: Int) = String.format(locale, "%.1f°", v / 10f)
    val (pitch, roll, edge) = tenths ?: return
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CompassColors.Card).padding(vertical = 12.dp)) {
        if (edge != null) Reading(stringResource(R.string.level_edge), show(edge), Modifier.weight(1f))
        else {
            Reading(stringResource(R.string.align_pitch), show(pitch), Modifier.weight(1f))
            Reading(stringResource(R.string.align_roll), show(roll), Modifier.weight(1f))
        }
        heading?.let { Reading(stringResource(R.string.align_heading), "$it°", Modifier.weight(1f)) }
    }
}

private fun tenths(degrees: Float) = (degrees * 10).roundToInt()

@Composable private fun Reading(label: String, value: String, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, color = CompassColors.Muted, fontSize = 13.sp, fontFamily = CompassFonts.Label)
    Text(value, color = CompassColors.Text, fontSize = 24.sp, fontFamily = CompassFonts.Mono, maxLines = 1)
}

/** Green or amber: fits or not. */
@Composable fun Dot(color: androidx.compose.ui.graphics.Color) = Box(Modifier.size(10.dp).clip(CircleShape).background(color))
