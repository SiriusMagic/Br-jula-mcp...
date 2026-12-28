package com.zirakusa.brujula.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.geo.EightEnd
import com.zirakusa.brujula.geo.GeoDesk
import com.zirakusa.brujula.ui.theme.CompassColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What «Preparar» shows. [eight]: how much of the figure-8 is done, null when not drawing; [turned]: the table's first reading is in. */
data class PrepareUi(val canCalibrate: Boolean = true, val calibrated: Boolean = false, val eight: Double? = null, @get:StringRes val eightSays: Int? = null,
    val tableDone: Boolean = false, val turned: Boolean = false, val reading: Boolean = false, @get:StringRes val tableSays: Int? = null)
class PrepareActions(val start: () -> Unit = {}, val done: () -> Unit = {}, val giveUp: () -> Unit = {}, val read: () -> Unit = {})

/** «Preparar»: the compass (a figure-8) and the back of the phone (the camera sticks out). Without the first, the strike is worth little. */
@Composable fun ColumnScope.GeoPrepare(desk: GeoDesk) {
    var eightSays by remember { mutableStateOf<Int?>(null) }
    var tableSays by remember { mutableStateOf<Int?>(null) }
    var first by remember { mutableStateOf<DoubleArray?>(null) }
    var reading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Leaving halfway through gives the compass back to the measurements.
    DisposableEffect(desk) { onDispose { desk.endEight(save = false) } }
    PrepareContent(PrepareUi(desk.canCalibrate, desk.ui.calibrated, desk.eight, eightSays, desk.tableDone, first != null, reading, tableSays), PrepareActions(
        start = { eightSays = null; desk.startEight() },
        done = { eightSays = when (desk.endEight(save = true)) { EightEnd.DONE -> R.string.geo_eight_done; EightEnd.MAGNET -> R.string.geo_eight_magnet; EightEnd.MISSING -> R.string.geo_eight_missing; null -> null } },
        giveUp = { desk.endEight(save = false) },
        read = {
            reading = true; tableSays = null
            scope.launch {
                delay(SETTLE_MS) // the touch still shakes it
                desk.tableStart(); delay(READ_MS)
                val now = desk.tableRead(); val before = first
                when {
                    now == null -> tableSays = R.string.geo_no_accelerometer
                    before == null -> first = now
                    else -> { tableSays = if (desk.saveTable(before, now)) R.string.geo_table_done else R.string.geo_table_bad; first = null }
                }
                reading = false
            }
        }))
}

@Composable fun ColumnScope.PrepareContent(ui: PrepareUi, actions: PrepareActions) = GeoPage {
    Panel {
        Head(stringResource(R.string.geo_eight_title))
        Soft(stringResource(if (ui.canCalibrate) R.string.geo_eight_help else R.string.geo_eight_none))
        val eight = ui.eight
        if (eight != null) {
            LinearProgressIndicator({ eight.toFloat() }, Modifier.fillMaxWidth(), color = CompassColors.Guide, trackColor = CompassColors.Chip)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(R.string.geo_done), strong = true, enabled = eight >= 1, onClick = actions.done)
                Pill(stringResource(R.string.cancel), onClick = actions.giveUp)
            }
        } else if (ui.canCalibrate) Pill(stringResource(if (ui.calibrated) R.string.geo_again else R.string.geo_start), strong = !ui.calibrated, onClick = actions.start)
        ui.eightSays?.let { Text(stringResource(it), color = if (it == R.string.geo_eight_done) CompassColors.Guide else CompassColors.Pending, fontSize = 15.sp) }
            ?: if (eight == null && ui.calibrated) Soft(stringResource(R.string.geo_ready)) else Unit
    }
    Panel {
        Head(stringResource(R.string.geo_table_title))
        Soft(stringResource(if (ui.turned) R.string.geo_table_second else R.string.geo_table_first))
        Pill(stringResource(if (ui.reading) R.string.geo_hands_off else R.string.geo_read), strong = !ui.tableDone, enabled = !ui.reading && ui.eight == null, onClick = actions.read)
        ui.tableSays?.let { Text(stringResource(it), color = if (it == R.string.geo_table_done) CompassColors.Guide else CompassColors.Pending, fontSize = 15.sp) }
            ?: if (!ui.turned && ui.tableDone) Soft(stringResource(R.string.geo_ready)) else Unit
    }
    Soft(stringResource(R.string.geo_professional))
}

private const val SETTLE_MS = 700L
private const val READ_MS = 1_500L
