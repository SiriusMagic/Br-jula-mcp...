package com.zirakusa.brujula.ui.screens

import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.zirakusa.brujula.BrujulaApplication
import com.zirakusa.brujula.R
import com.zirakusa.brujula.ui.AppActions
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import kotlinx.coroutines.delay

/** The four parts of «Geología». */
enum class GeoPart(@StringRes val label: Int) { MEASURE(R.string.geo_measure), PHOTO(R.string.geo_rock), LOG(R.string.geo_log), PREPARE(R.string.geo_prepare) }

/** «Geología»: strike and dip of a face of rock, its texture, the log and what must be set right first. The engine listens only while this is on screen. */
@Composable fun GeoScreen(state: CompassState, actions: AppActions, onBack: () -> Unit) {
    val context = LocalContext.current
    val desk = remember(context) { BrujulaApplication.of(context).geo }
    val view = LocalView.current
    var part by rememberSaveable { mutableIntStateOf(0) }
    LifecycleStartEffect(desk) { desk.start(); onStopOrDispose { desk.stop() } }
    LaunchedEffect(state.fix) { desk.onFix(state.fix) }
    GeoFrame(GeoPart.entries[part], { part = it.ordinal }, onBack) {
        when (GeoPart.entries[part]) {
            GeoPart.MEASURE -> {
                LaunchedEffect(desk) { while (true) { if (desk.tick()) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); delay(50) } }
                MeasureContent(desk.ui, state.locationAllowed, MeasureActions(desk::begin, { if (desk.finish()) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }, desk::takeNorth,
                    actions.askLocation, { part = GeoPart.PREPARE.ordinal }, { s, o, n -> desk.write(s, o, n) }, desk::save, desk::discard))
            }
            GeoPart.PHOTO -> GeoPhoto(desk)
            GeoPart.LOG -> GeoLog(desk)
            GeoPart.PREPARE -> GeoPrepare(desk)
        }
    }
}

/** Title, the four parts and the one being shown. */
@Composable fun GeoFrame(part: GeoPart, onPart: (GeoPart) -> Unit, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().background(CompassColors.Background).systemBarsPadding().imePadding()) {
        Box(Modifier.padding(16.dp)) { TitleBar(stringResource(R.string.geo_title), onBack) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(CircleShape).background(CompassColors.Chip).padding(4.dp).selectableGroup()) {
            GeoPart.entries.forEach { p ->
                val on = p == part
                Text(stringResource(p.label), Modifier.weight(1f).clip(CircleShape).background(if (on) CompassColors.Card else CompassColors.Chip)
                    .selectable(on, role = Role.Tab) { onPart(p) }.heightIn(min = 48.dp).padding(vertical = 14.dp), color = if (on) CompassColors.Accent else CompassColors.Text,
                    fontSize = 14.sp, fontFamily = CompassFonts.Label, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        content()
    }

/** A part that scrolls whole. */
@Composable internal fun ColumnScope.GeoPage(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

@Composable internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CompassColors.Card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable internal fun Soft(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = CompassColors.Muted, fontSize = 14.sp, lineHeight = 19.sp)
@Composable internal fun Head(text: String, modifier: Modifier = Modifier) = Text(text, modifier, fontSize = 18.sp, fontFamily = CompassFonts.Label)

/** A small button; [strong]: the one to press. */
@Composable internal fun Pill(label: String, strong: Boolean = false, enabled: Boolean = true, color: Color = CompassColors.Text, onClick: () -> Unit) =
    Text(label, Modifier.clip(CircleShape).background(if (strong && enabled) CompassColors.Accent else CompassColors.Chip).clickable(enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 14.dp), color = when { !enabled -> CompassColors.Muted; strong -> CompassColors.OnAccent; else -> color },
        fontSize = 15.sp, fontFamily = CompassFonts.Label, maxLines = 1)

/** One of several, in a row that slides. */
@Composable internal fun <T> Pick(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEach { (value, label) ->
            val on = value == selected
            Text(label, Modifier.clip(CircleShape).background(if (on) CompassColors.Accent else CompassColors.Chip).selectable(on, role = Role.RadioButton) { onSelect(value) }
                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 14.dp), color = if (on) CompassColors.OnAccent else CompassColors.Text, fontSize = 14.sp, maxLines = 1)
        }
    }
