package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Dms
import com.zirakusa.brujula.data.Fix
import com.zirakusa.brujula.data.Geo
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.Page
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import androidx.compose.ui.platform.LocalLocale
import kotlin.math.roundToInt

/** Barra de arriba: el nombre de la app en el centro (Inter 600) y Ajustes a la derecha, con una línea debajo. */
@Composable fun CompassTopBar(onSettings: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp)) {
        Text(stringResource(R.string.app_name).uppercase(LocalLocale.current.platformLocale), Modifier.align(Alignment.Center),
            fontFamily = CompassFonts.Label, fontSize = 15.sp, letterSpacing = 1.5.sp, color = CompassColors.Text)
        RoundButton(Icons.Outlined.Settings, stringResource(R.string.settings), Modifier.align(Alignment.CenterEnd), onClick = onSettings)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(CompassColors.Card))
}

/** La altitud del GPS en grande (JetBrains Mono, blanco), o por qué aún no hay. */
@Composable fun AltitudeReading(fix: Fix?, big: TextUnit) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(stringResource(R.string.altitude_label), Modifier.alignByBaseline(), fontFamily = CompassFonts.Label, fontSize = 15.sp, color = CompassColors.Muted)
    val metres = fix?.altitude
    if (metres == null) {
        Text(stringResource(R.string.altitude_unknown), fontFamily = CompassFonts.Label, fontSize = 13.sp, lineHeight = 17.sp, color = CompassColors.Muted,
            modifier = Modifier.alignByBaseline())
    } else Text(buildAnnotatedString {
        append(altitudeText(metres))
        withStyle(SpanStyle(fontSize = big * 0.42f)) { append(" m") }
    }, Modifier.alignByBaseline(), fontFamily = CompassFonts.Mono, fontSize = big, color = CompassColors.Text, maxLines = 1)
}

/** Tarjetas pequeñas con lo que de verdad se sabe del GPS: precisión, fuente y satélites (sin inventar datos). */
@Composable fun FixStats(state: CompassState, modifier: Modifier = Modifier) {
    val fix = state.fix ?: return
    val items = listOfNotNull(
        fix.accuracyM?.let { stringResource(R.string.stat_accuracy) to "±${it.roundToInt()} m" },
        stringResource(R.string.stat_source) to stringResource(if (fix.provider == "gps") R.string.source_gps_short else R.string.source_network),
        state.satellites?.takeIf { fix.provider == "gps" }?.let { stringResource(R.string.stat_satellites) to "${it.first}/${it.second}" },
    )
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (label, value) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(CompassColors.Card).padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(label, fontFamily = CompassFonts.Label, fontSize = 10.sp, letterSpacing = 0.8.sp, color = CompassColors.Muted, maxLines = 1)
                Text(value, fontFamily = CompassFonts.Mono, fontSize = 15.sp, color = CompassColors.Text, maxLines = 1)
            }
        }
    }
}

/**
 * Coordenadas (o pedir la ubicación con buenas maneras); tocar abre «Ubicación sin internet». Con la ubicación del
 * teléfono apagada, «Activar ubicación» abre los ajustes de Android.
 */
@Composable fun Position(state: CompassState, askLocation: () -> Unit, openLocationSettings: () -> Unit = {}) {
    val fix = state.fix
    when {
        !state.locationAllowed -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.location_why), color = CompassColors.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
            Button(askLocation, colors = ButtonDefaults.buttonColors(CompassColors.Card, CompassColors.Text)) {
                Text(stringResource(R.string.location_allow), fontFamily = CompassFonts.Label)
            }
        }
        fix == null && state.locationOff -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.location_off_title), color = CompassColors.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
            Button(openLocationSettings, colors = ButtonDefaults.buttonColors(CompassColors.Accent, CompassColors.OnAccent)) {
                Text(stringResource(R.string.location_turn_on), fontFamily = CompassFonts.Label)
            }
        }
        fix == null -> Text(stringResource(R.string.location_searching), Modifier.clickable { state.page = Page.LOCATION },
            color = CompassColors.Muted, fontSize = 15.sp)
        else -> Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = stringResource(R.string.location_title)) { state.page = Page.LOCATION }
            .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Coordinates(fix)
            Text(fixLine(state), color = CompassColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** «Norte verdadero · declinación 2,1° E», or why it is magnetic; and «Ir a Casa · 1,2 km» when a place is chosen. */
@Composable fun NorthLine(state: CompassState, align: TextAlign = TextAlign.Center) {
    val m = state.magnetic
    val north = when {
        state.usingTrueNorth && m != null -> stringResource(R.string.north_true_line,
            Geo.formatDeclination(m.declination, stringResource(R.string.east_short), stringResource(R.string.west_short)))
        state.trueNorth -> stringResource(R.string.north_true_waiting)
        else -> stringResource(R.string.north_magnetic_line)
    }
    Text(north, color = CompassColors.Muted, fontSize = 14.sp, textAlign = align, fontFamily = CompassFonts.Label)
    val goal = state.targetPlace
    if (goal != null) {
        val to = state.toTarget
        Text(if (to != null) stringResource(R.string.go_line, goal.name, Geo.formatDistance(to.first), to.second.roundToInt() % 360)
            else stringResource(R.string.go_line_waiting, goal.name), color = CompassColors.Guide, fontSize = 16.sp,
            fontFamily = CompassFonts.Label, textAlign = align, modifier = Modifier.padding(top = 4.dp))
    }
}

/** «GPS · ±5 m · 9 satélites» (or the network) under the coordinates. */
@Composable fun fixLine(state: CompassState): String {
    val fix = state.fix ?: return ""
    val source = stringResource(if (fix.provider == "gps") R.string.source_gps else R.string.source_network)
    val parts = listOfNotNull(source, fix.accuracyM?.let { "±${it.roundToInt()} m" },
        state.satellites?.takeIf { fix.provider == "gps" }?.let { pluralStringResource(R.plurals.satellites_short, it.first, it.first) })
    return parts.joinToString(" · ")
}

@Composable private fun Coordinates(fix: Fix) = Row(Modifier.fillMaxWidth()) {
    Coordinate(stringResource(if (Dms.isNorth(fix.latitude)) R.string.latitude_north else R.string.latitude_south),
        Dms.format(fix.latitude), Modifier.weight(1f))
    Coordinate(stringResource(if (Dms.isEast(fix.longitude)) R.string.longitude_east else R.string.longitude_west),
        Dms.format(fix.longitude), Modifier.weight(1f))
}

@Composable private fun Coordinate(label: String, value: String, modifier: Modifier) =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = CompassColors.Muted, fontSize = 13.sp, fontFamily = CompassFonts.Label)
        Text(value, fontSize = 20.sp, fontFamily = CompassFonts.Mono, color = CompassColors.Text, maxLines = 1)
    }
