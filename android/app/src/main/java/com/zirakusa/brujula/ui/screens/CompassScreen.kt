package com.zirakusa.brujula.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Directions
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import kotlin.math.roundToInt

/**
 * The compass. Vertical: the direction's name, the dial with the degrees in the middle and the altitude, with the
 * altitude ruler on the right; below, the heading ruler (0°–360°) and a panel with north, the GPS and the position.
 * Horizontal: the dial on the left, the readings in the middle and the altitude ruler on the right, the heading ruler
 * at the bottom. The dial ([Dial]) and its logic are the same in both.
 */
@Composable fun CompassScreen(state: CompassState, askLocation: () -> Unit, onSettings: () -> Unit) {
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Column(Modifier.fillMaxSize().background(CompassColors.Background).systemBarsPadding()) {
        CompassTopBar(onSettings)
        if (wide) Wide(state, askLocation) else Tall(state, askLocation)
    }
}

@Composable private fun ColumnScope.Tall(state: CompassState, askLocation: () -> Unit) {
    Row(Modifier.weight(1f).fillMaxWidth()) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, top = 12.dp, end = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            DirectionName(state, 30.sp, TextAlign.Center)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                DialWithDegrees(state, minOf(maxWidth, maxHeight))
            }
            Box(Modifier.fillMaxWidth().padding(bottom = 8.dp)) { AltitudeReading(state.fix, 44.sp) }
        }
        AltitudeRuler(state.fix?.altitude, stringResource(R.string.altitude_scale), Modifier.width(64.dp).fillMaxHeight().padding(vertical = 8.dp))
    }
    HeadingRuler(state.shownHeading.takeIf { state.hasReading }, state.toTarget?.second, stringResource(R.string.heading_scale),
        Modifier.fillMaxWidth().height(50.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(16.dp))
        .background(CompassColors.Card).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        NorthLine(state)
        FixStats(state, Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(6.dp))
        Position(state, askLocation)
    }
}

@Composable private fun ColumnScope.Wide(state: CompassState, askLocation: () -> Unit) {
    Row(Modifier.weight(1f).fillMaxWidth()) {
        BoxWithConstraints(Modifier.weight(0.44f).fillMaxHeight().padding(10.dp), contentAlignment = Alignment.Center) {
            DialWithDegrees(state, minOf(maxWidth, maxHeight))
        }
        // The readings scroll if the phone is very low, so they never cover the dial or the rulers.
        Box(Modifier.weight(0.56f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                DirectionName(state, 26.sp, TextAlign.Start)
                NorthLine(state, TextAlign.Start)
                Spacer(Modifier.height(12.dp))
                AltitudeReading(state.fix, 40.sp)
                FixStats(state, Modifier.padding(top = 12.dp))
                Spacer(Modifier.height(8.dp))
                Position(state, askLocation)
            }
        }
        AltitudeRuler(state.fix?.altitude, stringResource(R.string.altitude_scale), Modifier.width(64.dp).fillMaxHeight().padding(vertical = 6.dp))
    }
    HeadingRuler(state.shownHeading.takeIf { state.hasReading }, state.toTarget?.second, stringResource(R.string.heading_scale),
        Modifier.fillMaxWidth().height(46.dp))
}

/** «Noroeste» (Inter 600), or that the phone has no compass. */
@Composable private fun DirectionName(state: CompassState, size: TextUnit, align: TextAlign) {
    val names = stringArrayResource(R.array.directions_16)
    Text(
        when { !state.hasCompass -> stringResource(R.string.no_compass); !state.hasReading -> "—"
            else -> names[Directions.index16(state.shownHeading, state.points)] },
        Modifier.fillMaxWidth(), fontSize = if (state.hasCompass) size else 18.sp, textAlign = align,
        fontFamily = CompassFonts.Label, color = if (state.hasCompass) CompassColors.Text else CompassColors.Muted, maxLines = 2,
    )
}

/** The dial (unchanged) as a square of [side], with the degrees in JetBrains Mono in the middle. */
@Composable private fun DialWithDegrees(state: CompassState, side: Dp) {
    val letters = listOf(stringResource(R.string.letter_n), stringResource(R.string.letter_e),
        stringResource(R.string.letter_s), stringResource(R.string.letter_w))
    Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        Dial(state.shownHeading, letters, Modifier.fillMaxSize(), target = state.toTarget?.second, sun = state.sun)
        Text(if (state.hasReading) "${state.shownHeading.roundToInt() % 360}°" else "—",
            fontSize = (side.value * 0.15f).coerceIn(28f, 64f).sp, fontFamily = CompassFonts.Mono, color = CompassColors.Text)
    }
}
