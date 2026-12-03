package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Directions
import com.zirakusa.brujula.data.Geo
import com.zirakusa.brujula.data.NodeMap
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import kotlin.math.roundToInt

/**
 * «Mapa de nodos»: the saved places as numbered nodes joined in the order they were saved, with «Tú» where the phone is,
 * north up and a scale bar; below, each leg with its distance and direction from true north, and the total. No internet.
 */
@Composable fun NodeMapScreen(state: CompassState, onBack: () -> Unit) {
    val map = state.nodeMap
    val names = stringArrayResource(R.array.directions_16)
    Column(Modifier.fillMaxSize().background(CompassColors.Background).systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TitleBar(stringResource(R.string.node_map_title), onBack)
        Text(stringResource(R.string.node_map_hint), color = CompassColors.Muted, fontSize = 15.sp, lineHeight = 21.sp)
        Group { Nodes(map, stringResource(R.string.node_map_title)) }
        if (map.legs.isNotEmpty()) Group {
            Column(Modifier.padding(vertical = 12.dp)) {
                Text(stringResource(R.string.node_map_route), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), fontSize = 17.sp)
                map.legs.forEachIndexed { i, leg ->
                    if (i > 0) HorizontalDivider(color = CompassColors.Chip)
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text("${i + 1} → ${i + 2} · ${leg.from} → ${leg.to}", fontSize = 15.sp)
                        Text("${Geo.formatDistance(leg.metres)} · ${leg.bearing.roundToInt() % 360}° ${names[Directions.index16(leg.bearing, 16)]}",
                            color = CompassColors.Muted, fontSize = 14.sp)
                    }
                }
                HorizontalDivider(color = CompassColors.Chip)
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.node_map_total), Modifier.weight(1f), fontSize = 15.sp)
                    Text(Geo.formatDistance(map.total), fontSize = 15.sp)
                }
            }
        }
    }
}

/** The square map: route lines, nodes (accent; «Tú» green), names, «N» and the scale bar. */
@Composable private fun Nodes(map: NodeMap, label: String) {
    val text = rememberTextMeasurer()
    val you = stringResource(R.string.node_here)
    val ink = CompassColors.Text; val muted = CompassColors.Muted; val accent = CompassColors.Accent; val me = CompassColors.Guide
    val grid = CompassColors.Chip; val onAccent = CompassColors.OnAccent
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f).padding(12.dp).semantics { contentDescription = label }) {
        val size = this.size.width
        val margin = 36.dp.toPx()
        // A light grid, so the distances read at a glance.
        for (i in 1..3) {
            val p = size * i / 4
            drawLine(grid, Offset(p, 0f), Offset(p, size), 1.dp.toPx()); drawLine(grid, Offset(0f, p), Offset(size, p), 1.dp.toPx())
        }
        val points = map.nodes.associateWith { map.pixel(it, size, margin).let { (x, y) -> Offset(x, y) } }
        val saved = map.nodes.filter { it.number > 0 }
        saved.zipWithNext { a, b -> drawLine(accent, points.getValue(a), points.getValue(b), 3.dp.toPx()) }
        map.nodes.firstOrNull { it.number == 0 }?.let { here ->
            saved.forEach { drawLine(me.copy(alpha = 0.5f), points.getValue(here), points.getValue(it), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))) }
        }
        // «Tú» first (smaller, its name above), so a saved point next to it stays readable on top.
        map.nodes.sortedBy { it.number != 0 }.forEach { node ->
            val at = points.getValue(node)
            val me0 = node.number == 0
            val radius = (if (me0) 8 else 13).dp.toPx()
            drawCircle(if (me0) me else accent, radius, at)
            drawCircle(ink.copy(alpha = 0.25f), radius, at, style = Stroke(1.dp.toPx()))
            if (!me0) label(text, node.number.toString(), at, onAccent, 12f, centred = true, middle = true)
            if (me0) label(text, you, Offset(at.x, at.y - 30.dp.toPx()), me, 13f, centred = true)
            else label(text, node.name, Offset(at.x, at.y + 16.dp.toPx()), ink, 13f, centred = true)
        }
        label(text, "N ↑", Offset(size - 22.dp.toPx(), 4.dp.toPx()), ink, 15f)
        val bar = map.scaleBar
        val px = ((size / 2 - margin) / map.span * bar).toFloat()
        val y = size - 10.dp.toPx()
        drawLine(muted, Offset(8.dp.toPx(), y), Offset(8.dp.toPx() + px, y), 2.dp.toPx())
        label(text, Geo.formatDistance(bar), Offset(8.dp.toPx(), y - 18.dp.toPx()), muted, 12f)
    }
}

private fun DrawScope.label(measurer: TextMeasurer, value: String, at: Offset, colour: androidx.compose.ui.graphics.Color, size: Float, centred: Boolean = false, middle: Boolean = false) {
    val layout = measurer.measure(value, TextStyle(color = colour, fontSize = size.sp))
    val x = if (centred) at.x - layout.size.width / 2f else at.x
    val y = if (middle) at.y - layout.size.height / 2f else at.y
    drawText(layout, topLeft = Offset(x.coerceIn(0f, (this.size.width - layout.size.width).coerceAtLeast(0f)), y))
}
