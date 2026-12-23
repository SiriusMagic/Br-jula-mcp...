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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.ScreenShape
import com.zirakusa.brujula.ui.AppActions
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors

/**
 * The compass page. Tall: the big reading (degrees, point and name), the dial (touch to lock the heading; the object of
 * «Alineación» in its middle) with the altitude ruler on the right; below, the heading ruler (0°–360°) and a panel with north, the GPS,
 * the barometer and the position. Wide (landscape, or 600 dp and more): the dial on the left, the readings in the middle
 * and the altitude ruler on the right, the heading ruler at the bottom. The dial ([Dial]) and its logic are the same.
 */
@Composable fun CompassScreen(state: CompassState, actions: AppActions, onAlign: () -> Unit) {
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp().value.toInt() }
    val wide = ScreenShape.wide(width, LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On a short phone the page scrolls, so the dial never shrinks to nothing.
        val short = !wide && maxHeight < 660.dp
        val square = maxWidth
        Column(Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
            if (wide) Wide(state, actions, onAlign)
            else Tall(state, actions, onAlign, if (short) Modifier.height(square + 130.dp) else Modifier.weight(1f))
        }
    }
}

@Composable private fun Tall(state: CompassState, actions: AppActions, onAlign: () -> Unit, modifier: Modifier) {
    Row(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, top = 8.dp, end = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            BigReadout(state, 46.sp, Alignment.CenterHorizontally)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                LockableDial(state, minOf(maxWidth, maxHeight))
            }
            DialFooter(state, onAlign)
            Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp)) { AltitudeReading(state.fix, 30.sp) }
        }
        AltitudeRuler(state.fix?.altitude, stringResource(R.string.altitude_scale), Modifier.width(64.dp).fillMaxHeight().padding(vertical = 8.dp))
    }
    HeadingRuler({ state.drawnShown.takeIf { state.hasReading } }, state.toTarget?.second, stringResource(R.string.heading_scale),
        Modifier.fillMaxWidth().height(46.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp))
        .background(CompassColors.Card).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        NorthLine(state)
        FixStats(state, Modifier.padding(top = 8.dp))
        PressureLine(state, Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(6.dp))
        Position(state, actions.askLocation, actions.openLocationSettings)
    }
}

@Composable private fun ColumnScope.Wide(state: CompassState, actions: AppActions, onAlign: () -> Unit) {
    Row(Modifier.weight(1f).fillMaxWidth()) {
        BoxWithConstraints(Modifier.weight(0.5f).fillMaxHeight().padding(10.dp), contentAlignment = Alignment.Center) {
            LockableDial(state, minOf(maxWidth, maxHeight))
        }
        // The readings scroll if the phone is very low, so they never cover the dial or the rulers.
        Box(Modifier.weight(0.5f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                BigReadout(state, 44.sp, Alignment.Start)
                Spacer(Modifier.height(6.dp))
                DialFooter(state, onAlign, TextAlign.Start)
                Spacer(Modifier.height(6.dp))
                NorthLine(state, TextAlign.Start)
                Spacer(Modifier.height(10.dp))
                AltitudeReading(state.fix, 34.sp)
                FixStats(state, Modifier.padding(top = 10.dp))
                PressureLine(state, Modifier.padding(top = 10.dp))
                Spacer(Modifier.height(8.dp))
                Position(state, actions.askLocation, actions.openLocationSettings)
            }
        }
        AltitudeRuler(state.fix?.altitude, stringResource(R.string.altitude_scale), Modifier.width(64.dp).fillMaxHeight().padding(vertical = 6.dp))
    }
    HeadingRuler({ state.drawnShown.takeIf { state.hasReading } }, state.toTarget?.second, stringResource(R.string.heading_scale),
        Modifier.fillMaxWidth().height(46.dp))
}
