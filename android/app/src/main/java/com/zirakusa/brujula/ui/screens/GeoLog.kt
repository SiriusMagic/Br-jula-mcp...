package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Rock
import com.zirakusa.brujula.data.RockBook
import com.zirakusa.brujula.data.Structure
import com.zirakusa.brujula.geo.GeoDesk
import com.zirakusa.brujula.geo.RockFiles
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import com.zirakusa.stonegeo.core.GeoTools
import com.zirakusa.stonegeo.core.PlottedPlane
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/** What leaves the log, always by the person's hand. */
enum class Export(val label: Int, val file: String, val type: String) {
    CSV(R.string.geo_csv, "geologia.csv", "text/csv"), MAP(R.string.geo_geojson, "geologia.geojson", "application/geo+json"),
    NET(R.string.geo_stereonet, "estereograma.svg", "image/svg+xml")
}
class LogUi(val rocks: List<Rock>, val planes: List<PlottedPlane>)

/** «Registro»: every measurement and photo saved on this phone, their stereonet, and how to take them elsewhere. */
@Composable fun ColumnScope.GeoLog(desk: GeoDesk) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var only by remember { mutableStateOf<Structure?>(null) }
    var log by remember { mutableStateOf<LogUi?>(null) }
    var open by remember { mutableStateOf<Rock?>(null) }
    LaunchedEffect(desk.revision, only) {
        log = withContext(Dispatchers.IO) { LogUi(desk.book.rocks(), GeoTools.stereonet(RockBook.only(desk.book.log(), only))) }
    }
    log?.let { all -> LogContent(all, only, { only = it }, { open = it }) { e ->
        scope.launch {
            val text = withContext(Dispatchers.IO) { val t = RockBook.only(desk.book.log(), only); when (e) { Export.CSV -> GeoTools.csv(t); Export.MAP -> GeoTools.geoJson(t); Export.NET -> GeoTools.stereonetSvg(t) } }
            RockFiles.share(context, e.file, text, e.type)
        }
    } }
    open?.let { rock -> RockDialog(rock, onSave = { s, over, name, notes -> desk.edit(rock.id, s, over, name, notes); open = null }, onDelete = { desk.delete(rock.id); open = null }) { open = null } }
}

@Composable fun ColumnScope.LogContent(all: LogUi, only: Structure?, onOnly: (Structure?) -> Unit, onOpen: (Rock) -> Unit, onExport: (Export) -> Unit) {
    if (all.rocks.isEmpty()) return GeoPage { Soft(stringResource(R.string.geo_log_empty)) }
    val shown = remember(all, only) { all.rocks.filter { only == null || it.structure == only } }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Pick(listOf<Pair<Structure?, String>>(null to stringResource(R.string.geo_all)) + Structure.entries.filter { s -> all.rocks.any { it.structure == s } }.map { it to stringResource(it.label) }, only, onOnly) }
        if (all.planes.isNotEmpty()) item { Panel {
            Head(stringResource(R.string.geo_stereonet))
            Stereonet(all.planes)
            Soft(stringResource(R.string.geo_stereonet_help))
        } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Export.entries.forEach { e -> if (e != Export.NET || all.planes.isNotEmpty()) Pill(stringResource(e.label)) { onExport(e) } }
        } }
        items(shown, key = { it.id }) { rock -> Entry(rock) { onOpen(rock) } }
    }
}

/** «N45°E / 30°SE», the line of a lineation, only the dip without north, or a rock's name. */
@Composable internal fun rockTitle(rock: Rock): String {
    val r = rock.reading; val line = r?.line
    return when {
        rock.structure == Structure.LINEATION && line != null -> stringResource(R.string.geo_line, azimuth(line.trend), number(line.plunge, "%.0f"))
        r != null -> r.quadrantText ?: stringResource(R.string.geo_only_dip, number(r.dip, "%.0f"))
        else -> rock.name.ifEmpty { stringResource(R.string.geo_photo_unnamed) }
    }
}

@Composable private fun Entry(rock: Rock, onOpen: () -> Unit) = Panel(Modifier.clickable(onClick = onOpen)) {
    Text(rockTitle(rock), fontSize = 18.sp, fontFamily = CompassFonts.Mono)
    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, LocalLocale.current.platformLocale).format(Date(rock.time))
    Soft(listOfNotNull(rock.id, rock.structure?.let { stringResource(it.label) }, if (rock.overturned) stringResource(R.string.geo_overturned) else null, time).joinToString(" · "))
    if (rock.notes.isNotEmpty()) Soft(rock.notes)
}

/** Lower hemisphere, equal area: dots are poles, curves are planes. */
@Composable internal fun Stereonet(planes: List<PlottedPlane>) {
    val ink = CompassColors.Text; val soft = CompassColors.Muted; val accent = CompassColors.Accent
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val r = size.minDimension * 0.46f
        fun at(p: Pair<Float, Float>) = Offset(center.x + p.first * r, center.y - p.second * r)
        drawCircle(ink, r, style = Stroke(1.5.dp.toPx()))
        drawLine(ink, at(0f to 1f), at(0f to 0.92f), 3.dp.toPx())
        planes.forEach { p ->
            val path = Path()
            p.arc.forEachIndexed { i, q -> at(q).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
            drawPath(path, soft.copy(alpha = 0.5f), style = Stroke(1.dp.toPx()))
        }
        planes.forEach { drawCircle(accent, 4.dp.toPx(), at(it.pole)) }
    }
}
