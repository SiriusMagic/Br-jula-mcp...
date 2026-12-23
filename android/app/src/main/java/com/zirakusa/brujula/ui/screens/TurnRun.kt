package com.zirakusa.brujula.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.TurnPhase
import com.zirakusa.brujula.data.TurnState
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What is read on the screen while turning, already rounded: it only changes (and repaints) when the number does. */
private data class Shown(val whole: Int, val turns: Int, val sets: Int, val left: Int?, val arrived: Boolean)

private fun shown(t: TurnState) = Shown(t.degrees.roundToInt(), t.turns, t.sets, t.remaining?.let { ceil(it).toInt() }, t.arrived)

/** «90° a la derecha», for the card and for TalkBack. */
@Composable fun turnedText(whole: Int): String = when {
    whole > 0 -> stringResource(R.string.turned_right, whole)
    whole < 0 -> stringResource(R.string.turned_left, -whole)
    else -> "0°"
}

/** A turn under way, paused or finished: the degrees as big as the screen allows, the way, the bar, turns and sets. */
@Composable fun TurnRun(state: CompassState, phase: TurnPhase) {
    val now by remember(state) { derivedStateOf { shown(state.turn) } }
    val t = state.turnSetup
    val color = when { now.arrived -> CompassColors.Guide; phase == TurnPhase.PAUSED -> CompassColors.Muted; else -> CompassColors.Text }
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val status = when {
        phase == TurnPhase.DONE -> stringResource(R.string.turn_done)
        phase == TurnPhase.PAUSED -> stringResource(R.string.turn_paused)
        now.arrived -> stringResource(R.string.turn_arrived)
        t.goal == null -> stringResource(R.string.turn_free_running)
        else -> stringResource(if (t.side < 0) R.string.turn_goal_left else R.string.turn_goal_right, t.goal)
    }
    if (wide) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Degrees(now, color, Modifier.weight(1.25f).fillMaxHeight())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) { Status(status, now.arrived); Rest(state, phase, now) }
    } else Column(Modifier.fillMaxSize()) {
        Status(status, now.arrived); Degrees(now, color, Modifier.weight(1f).fillMaxWidth()); Rest(state, phase, now)
    }
}

@Composable private fun Status(status: String, arrived: Boolean) =
    Text(status, Modifier.fillMaxWidth().padding(top = 20.dp, start = 16.dp, end = 16.dp).semantics { liveRegion = LiveRegionMode.Assertive },
        color = if (arrived) CompassColors.Guide else CompassColors.Muted, fontSize = 22.sp, lineHeight = 27.sp, fontFamily = CompassFonts.Label, textAlign = TextAlign.Center)

/** The number, as large as fits, and the way turned. */
@Composable private fun Degrees(now: Shown, color: Color, modifier: Modifier) {
    val spoken = turnedText(now.whole)
    BoxWithConstraints(modifier.padding(horizontal = 12.dp).clearAndSetSemantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
        val digits = abs(now.whole).toString()
        // A figure is 0.6 of its size wide and the small ° takes as much as a third of one. Three figures at least, so it does not breathe.
        val size = with(LocalDensity.current) { min(maxWidth / ((maxOf(digits.length, 3) + 0.45f) * 0.6f), (maxHeight - 56.dp) / 1.15f).toSp() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(buildAnnotatedString {
                append(digits)
                withStyle(SpanStyle(fontSize = size * 0.45f, baselineShift = BaselineShift(0.4f), color = if (now.arrived) CompassColors.Guide else CompassColors.Accent)) { append("°") }
            }, fontSize = size, lineHeight = size, fontFamily = CompassFonts.Mono, color = color, maxLines = 1, softWrap = false)
            Text(when { now.whole > 0 -> stringResource(R.string.turn_right) + "  →"; now.whole < 0 -> "←  " + stringResource(R.string.turn_left); else -> " " },
                fontSize = 32.sp, fontFamily = CompassFonts.Label, color = color)
        }
    }
}

/** The bar, the turns, the sets and what is left, and the two big buttons. */
@Composable private fun Rest(state: CompassState, phase: TurnPhase, now: Shown) {
    val t = state.turnSetup
    if (t.goal != null) TurnBar(state, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(18.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Figure(now.turns.toString(), pluralStringResource(R.plurals.turn_turns, now.turns), Modifier.weight(1f))
        if (t.repeat) Figure(now.sets.toString(), pluralStringResource(R.plurals.turn_sets, now.sets), Modifier.weight(1f))
        now.left?.let { Figure("$it°", stringResource(R.string.turn_left_to_go), Modifier.weight(1f)) }
    }
    sourceNotice(t.source)?.let { Text(it, Modifier.fillMaxWidth().padding(horizontal = 20.dp), color = CompassColors.Pending, fontSize = 13.sp, textAlign = TextAlign.Center) }
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BigButton(stringResource(R.string.turn_finish), CompassColors.Card, CompassColors.Text, Modifier.weight(1f)) { state.stopTurn() }
        when (phase) {
            TurnPhase.RUNNING -> BigButton(stringResource(R.string.turn_pause), CompassColors.Accent, CompassColors.OnAccent, Modifier.weight(1f)) { state.pauseTurn() }
            TurnPhase.PAUSED -> BigButton(stringResource(R.string.turn_resume), CompassColors.Accent, CompassColors.OnAccent, Modifier.weight(1f)) { state.resumeTurn() }
            else -> BigButton(stringResource(R.string.turn_again), CompassColors.Accent, CompassColors.OnAccent, Modifier.weight(1f)) { state.startTurn() }
        }
    }
}

/** How much of the set is done, filling towards the side of the goal. Read while drawing. */
@Composable private fun TurnBar(state: CompassState, modifier: Modifier) = Canvas(modifier) {
    val t = state.turn
    val round = CornerRadius(size.height / 2, size.height / 2)
    drawRoundRect(CompassColors.Chip, cornerRadius = round)
    val done = (size.width * if (t.arrived) 1f else t.progress).coerceAtLeast(size.height)
    if (t.progress > 0f || t.arrived) drawRoundRect(if (t.arrived) CompassColors.Guide else CompassColors.Accent,
        Offset(if (t.side < 0) size.width - done else 0f, 0f), Size(done, size.height), round)
}

@Composable private fun Figure(value: String, label: String, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, fontSize = 34.sp, fontFamily = CompassFonts.Mono, color = CompassColors.Text, maxLines = 1)
    Text(label, fontSize = 14.sp, fontFamily = CompassFonts.Label, color = CompassColors.Muted, maxLines = 1)
}
