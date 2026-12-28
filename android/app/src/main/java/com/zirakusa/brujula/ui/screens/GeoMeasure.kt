package com.zirakusa.brujula.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Reading
import com.zirakusa.brujula.data.Structure
import com.zirakusa.brujula.geo.MeasureUi
import com.zirakusa.brujula.geo.Problem
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import com.zirakusa.stonegeo.core.North

class MeasureActions(val begin: () -> Unit = {}, val end: () -> Unit = {}, val takeNorth: () -> Unit = {}, val askLocation: () -> Unit = {}, val prepare: () -> Unit = {},
    val write: (Structure, Boolean, String) -> Unit = { _, _, _ -> }, val save: () -> Unit = {}, val discard: () -> Unit = {})

@get:StringRes val Structure.label get() = when (this) {
    Structure.BEDDING -> R.string.geo_bedding; Structure.FOLIATION -> R.string.geo_foliation; Structure.JOINT -> R.string.geo_joint; Structure.FAULT -> R.string.geo_fault
    Structure.VEIN -> R.string.geo_vein; Structure.CONTACT -> R.string.geo_contact; Structure.LINEATION -> R.string.geo_lineation; Structure.OTHER -> R.string.geo_other
}

@Composable internal fun number(x: Number, pattern: String): String = String.format(LocalLocale.current.platformLocale, pattern, x.toDouble())
/** «045°»; 360 is 000. */
@Composable internal fun azimuth(x: Number) = number(Math.floorMod(Math.round(x.toDouble()), 360L), "%03.0f°")

/**
 * «Medir»: the back of the phone against the rock and a finger held on the button; after a second and a half it vibrates and is
 * measured, so nobody has to see the screen. Several of the same face are averaged until «Guardar».
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun ColumnScope.MeasureContent(ui: MeasureUi, locationAllowed: Boolean, actions: MeasureActions) = GeoPage {
    val live = ui.live
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Big(R.string.geo_strike, live?.strike?.let { azimuth(it) })
            Big(R.string.geo_dip, live?.dip?.let { number(it, "%.0f°") })
            Big(R.string.geo_towards, live?.dipDirection?.let { azimuth(it) })
        }
        Soft(when {
            !ui.hasCompass -> stringResource(R.string.geo_no_compass)
            live?.north == North.COMPASS -> stringResource(R.string.geo_north_compass, number(live.fieldUt ?: 0f, "%.0f"))
            live?.north == North.GYRO -> stringResource(R.string.geo_north_gyro, live.northAge.toInt())
            else -> stringResource(R.string.geo_north_looking)
        })
        val fix = ui.fix
        Soft(if (fix == null) stringResource(R.string.geo_no_position) else listOfNotNull(ui.utm?.let { stringResource(R.string.geo_utm, it) }, fix.accuracyM?.let { "± ${number(it, "%.0f")} m" },
            ui.declination?.let { stringResource(R.string.geo_declination, number(it, "%.1f")) }).joinToString(" · "))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ui.hasCompass) Pill(stringResource(R.string.geo_take_north), onClick = actions.takeNorth)
            if (!locationAllowed) Pill(stringResource(R.string.geo_allow_position), onClick = actions.askLocation)
        }
    }
    if (ui.hasCompass && !ui.calibrated) Panel {
        Text(stringResource(R.string.geo_not_ready), color = CompassColors.Pending, fontSize = 14.sp, lineHeight = 19.sp)
        Pill(stringResource(R.string.geo_go_prepare), onClick = actions.prepare)
    }
    HoldButton(ui.holding, if (ui.holding) live?.progress ?: 0f else 0f, actions)
    ui.problem?.let { Text(stringResource(if (it == Problem.SHORT) R.string.geo_too_short else R.string.geo_no_accelerometer), color = CompassColors.Danger, fontSize = 15.sp) }
    ui.saved?.let { Text(stringResource(R.string.geo_saved, it), color = CompassColors.Guide, fontSize = 15.sp) }
    val last = ui.taken.lastOrNull()
    if (last == null) Soft(stringResource(R.string.geo_how)) else Taken(ui, last, actions)
}

@Composable private fun Big(@StringRes label: Int, value: String?) = Column {
    Text(stringResource(label), color = CompassColors.Muted, fontSize = 13.sp)
    Text(value ?: "—", fontSize = 34.sp, fontFamily = CompassFonts.Mono, maxLines = 1)
}

/** Fills while it measures. A screen reader can't hold a finger down: there one tap measures by itself. */
@Composable private fun HoldButton(holding: Boolean, progress: Float, actions: MeasureActions) {
    val now by rememberUpdatedState(actions)
    Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(28.dp)).background(CompassColors.Card)
        .semantics(mergeDescendants = true) { role = Role.Button; onClick { now.begin(); true } }
        .pointerInput(Unit) { detectTapGestures(onPress = { now.begin(); tryAwaitRelease(); now.end() }) }) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(if (holding) progress.coerceIn(0f, 1f) else 1f).background(if (holding) CompassColors.Accent.copy(alpha = 0.45f) else CompassColors.Accent))
        Text(stringResource(if (holding) R.string.geo_keep_still else R.string.geo_hold), Modifier.align(Alignment.Center).padding(16.dp),
            color = if (holding) CompassColors.Text else CompassColors.OnAccent, fontSize = 21.sp, fontFamily = CompassFonts.Label, textAlign = TextAlign.Center)
    }
}

/** What was just measured, how good it is and what to call it. */
@Composable private fun Taken(ui: MeasureUi, last: Reading, actions: MeasureActions) = Panel {
    Text(last.quadrantText ?: stringResource(R.string.geo_only_dip, number(last.dip, "%.0f")), fontSize = 24.sp, fontFamily = CompassFonts.Mono)
    val sigma = last.strikeSigma?.let { stringResource(R.string.geo_error, number(it, "%.0f"), number(last.dipSigma, "%.0f")) }
    listOfNotNull(last.azimuthText, sigma).takeIf { it.isNotEmpty() }?.let { Soft(it.joinToString("  ·  ")) }
    GradeLine(last.grade)
    last.flags.forEach { key -> flagText(key)?.let { Soft("• " + stringResource(it)) } }
    val mean = ui.mean
    if (mean != null) Text(stringResource(R.string.geo_mean, ui.taken.size, mean.plane.quadrantText, number(mean.spread, "%.1f°")), fontSize = 15.sp)
    else Soft(stringResource(R.string.geo_repeat))
    Pick(Structure.entries.map { it to stringResource(it.label) }, ui.structure) { actions.write(it, ui.overturned, ui.notes) }
    if (ui.structure == Structure.LINEATION) Soft(stringResource(R.string.geo_lineation_help))
    else Overturned(ui.overturned) { actions.write(ui.structure, it, ui.notes) }
    OutlinedTextField(ui.notes, { actions.write(ui.structure, ui.overturned, it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.geo_notes)) })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(R.string.save), strong = true, onClick = actions.save)
        Pill(stringResource(R.string.geo_discard), onClick = actions.discard)
    }
}

@Composable internal fun GradeLine(grade: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    val (text, color) = when (grade) { "good" -> R.string.geo_good to CompassColors.Guide; "fair" -> R.string.geo_fair to CompassColors.Pending; else -> R.string.geo_poor to CompassColors.Danger }
    Dot(color); Text(stringResource(text), fontSize = 16.sp)
}

@Composable internal fun Overturned(on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.geo_overturned), Modifier.weight(1f).padding(end = 12.dp), fontSize = 15.sp)
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = CompassColors.Accent, checkedThumbColor = CompassColors.OnAccent))
    }

/** The engine's warnings in words. */
@StringRes fun flagText(key: String): Int? = when (key) {
    "moved" -> R.string.geo_flag_moved; "magnetic_disturbance" -> R.string.geo_flag_magnet; "north_carried" -> R.string.geo_flag_gyro; "north_old" -> R.string.geo_flag_old
    "no_north" -> R.string.geo_flag_no_north; "no_declination" -> R.string.geo_flag_magnetic; "model_expired" -> R.string.geo_flag_model; "needs_calibration" -> R.string.geo_flag_eight
    "near_horizontal" -> R.string.geo_flag_flat; "near_vertical" -> R.string.geo_flag_vertical; "underside" -> R.string.geo_flag_under; "gravity_off" -> R.string.geo_flag_gravity
    else -> null
}
