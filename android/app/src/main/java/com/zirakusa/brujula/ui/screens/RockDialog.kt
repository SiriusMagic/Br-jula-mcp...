package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Rock
import com.zirakusa.brujula.data.RockPlane
import com.zirakusa.brujula.data.Structure
import com.zirakusa.brujula.geo.GeoDesk
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import com.zirakusa.stonegeo.core.GeoTools

/** One record: its numbers, which don't change, and what the person wrote, which does. Deleting asks first. */
@Composable fun RockDialog(rock: Rock, onSave: (Structure?, Boolean, String, String) -> Unit, onDelete: () -> Unit, utm: (Double, Double) -> String? = GeoTools::utm, onClose: () -> Unit) {
    var structure by remember { mutableStateOf(rock.structure) }
    var overturned by remember { mutableStateOf(rock.overturned) }
    var name by remember { mutableStateOf(rock.name) }
    var notes by remember { mutableStateOf(rock.notes) }
    var deleting by remember { mutableStateOf(false) }
    if (deleting) return AlertDialog({ deleting = false }, title = { Text(stringResource(R.string.geo_delete_question, rock.id)) }, text = { Text(stringResource(R.string.geo_delete_warning)) },
        confirmButton = { TextButton(onDelete) { Text(stringResource(R.string.geo_delete), color = CompassColors.Danger) } },
        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } })
    AlertDialog(onClose, modifier = Modifier.fillMaxWidth().padding(20.dp), properties = DialogProperties(usePlatformDefaultWidth = false), title = { Text(rock.id) },
        confirmButton = { TextButton({ onSave(structure, overturned && structure != Structure.LINEATION, name, notes) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton({ deleting = true }) { Text(stringResource(R.string.geo_delete), color = CompassColors.Danger) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(rockTitle(rock), color = CompassColors.Text, fontSize = 20.sp, fontFamily = CompassFonts.Mono)
            rock.at?.let { at -> utm(at.latitude, at.longitude)?.let { Soft(stringResource(R.string.geo_utm, it)) } }
            val r = rock.reading
            if (r != null) {
                GradeLine(r.grade)
                r.flags.forEach { key -> flagText(key)?.let { Soft("• " + stringResource(it)) } }
                val strike = r.strike
                if (strike != null && structure != Structure.LINEATION) Section(RockPlane(strike, r.dip))
                Pick(Structure.entries.map { it to stringResource(it.label) }, structure) { structure = it }
                if (structure != Structure.LINEATION) Overturned(overturned) { overturned = it }
            }
            OutlinedTextField(name, { name = it.take(NAME) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.geo_rock_name)) }, singleLine = true)
            OutlinedTextField(notes, { notes = it.take(GeoDesk.MAX_NOTES) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.geo_notes)) })
        } })
}

/** The pole, and how steep the plane looks on a vertical cut: a road cutting, a trench. */
@Composable private fun Section(plane: RockPlane) {
    var cut by remember { mutableStateOf("") }
    Soft(stringResource(R.string.geo_pole, azimuth(plane.pole.trend), number(plane.pole.plunge, "%.0f")))
    OutlinedTextField(cut, { t -> cut = t.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.geo_section)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    cut.toIntOrNull()?.takeIf { it <= 360 }?.let { Text(stringResource(R.string.geo_apparent, number(plane.apparentDip(it.toDouble()), "%.0f")), color = CompassColors.Text, fontSize = 16.sp) }
}

internal const val NAME = 60
