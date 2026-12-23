package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import com.zirakusa.brujula.data.Angles
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.ui.theme.CompassColors

/**
 * The dial: a mark every 2°, a longer one every 30° with its number outside, the letters
 * N (with a small triangle in the accent) E S O inside, all turning with the heading so north stays north. The accent line
 * at the top stays still: it is where the phone points. Optional: the sun (yellow) and the place of «Ir a» (green arrow),
 * as directions in the same frame as [heading], which is read while drawing: turning repaints the dial and recomposes nothing. With a [locked] heading, a bar and a dot mark it on the ring of marks and
 * an arc along that ring joins it to the top line ([arc] colour: how far off). In the middle, the level: a fixed cross in a ring and the bubble
 * ([bubble], -1…1 on each axis), green when [level].
 */
@Composable fun Dial(heading: () -> Float, letters: List<String>, modifier: Modifier = Modifier, target: Float? = null, sun: Float? = null,
    locked: Float? = null, arc: (off: Float) -> Color = { Color.Unspecified }, bubble: Pair<Float, Float>? = null, level: Boolean = false) {
    val measurer = rememberTextMeasurer()
    val text = CompassColors.Text
    val tick = CompassColors.Tick
    val accent = CompassColors.Accent
    val muted = CompassColors.Muted
    val guide = CompassColors.Guide
    val sunColor = CompassColors.Sun
    val goal = CompassColors.Goal
    val numbers = remember(measurer) {
        (0 until 360 step 30).map { measurer.measure(it.toString(), TextStyle(fontSize = 14.sp)) }
    }
    val names = remember(measurer, letters) {
        letters.map { measurer.measure(it, TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Medium)) }
    }
    Canvas(modifier.aspectRatio(1f)) {
        val r = size.minDimension / 2
        val c = center
        val now = heading()
        val lockColor = locked?.let { arc(Angles.diff(now, it)) } ?: accent
        rotate(-now, c) {
            for (deg in 0 until 360 step 2) {
                val long = deg % 30 == 0
                rotate(deg.toFloat(), c) {
                    drawLine(if (long) text else tick, Offset(c.x, c.y - r * 0.88f), Offset(c.x, c.y - r * (if (long) 0.74f else 0.79f)),
                        strokeWidth = (if (long) 2.4f else 1.3f).dp.toPx(), cap = StrokeCap.Round)
                }
            }
            numbers.forEachIndexed { i, layout -> rotate(i * 30f, c) { centred(layout, text, c.y - r * 0.955f) } }
            names.forEachIndexed { i, layout -> rotate(i * 90f, c) { centred(layout, text, c.y - r * 0.56f) } }
            val tip = c.y - r * 0.715f
            val half = 7.dp.toPx()
            drawPath(Path().apply { moveTo(c.x, tip); lineTo(c.x - half, tip + half * 1.5f); lineTo(c.x + half, tip + half * 1.5f); close() }, accent)
            // The sun, where it is now: north without trusting the magnetometer.
            sun?.let { rotate(it, c) { drawCircle(sunColor, 9.dp.toPx(), Offset(c.x, c.y - r * 0.64f)); drawCircle(sunColor.copy(alpha = .3f), 15.dp.toPx(), Offset(c.x, c.y - r * 0.64f)) } }
            // «Ir a»: a big arrow towards the chosen place.
            target?.let {
                rotate(it, c) {
                    val t = c.y - r * 0.70f; val w = 13.dp.toPx()
                    drawPath(Path().apply { moveTo(c.x, t - w * 0.6f); lineTo(c.x - w, t + w * 1.4f); lineTo(c.x, t + w * 0.8f); lineTo(c.x + w, t + w * 1.4f); close() }, goal)
                }
            }
            // The locked heading: a bar across the ring of marks and a dot on it, turning with the dial.
            locked?.let {
                rotate(it, c) {
                    drawLine(lockColor, Offset(c.x, c.y - r * 0.92f), Offset(c.x, c.y - r * 0.70f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(lockColor, 5.dp.toPx(), Offset(c.x, c.y - r * ARC))
                }
            }
        }
        // The deviation: an arc along the ring of marks, from the top line (where the phone points) to the lock.
        locked?.let {
            val off = Angles.diff(now, it)
            val box = Size(r * ARC * 2, r * ARC * 2)
            val corner = Offset(c.x - r * ARC, c.y - r * ARC)
            drawArc(lockColor.copy(alpha = 0.25f), -90f, off, useCenter = false, topLeft = corner, size = box, style = Stroke(r * 0.14f))
            drawArc(lockColor, -90f, off, useCenter = false, topLeft = corner, size = box, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        }
        bubble?.let { (bx, by) -> levelCross(r, bx, by, if (level) guide else muted, tick) }
        drawLine(accent, Offset(c.x, c.y - r * 0.995f), Offset(c.x, c.y - r * 0.70f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** The cross and ring of the level in the middle of the dial, and the bubble that floats to the higher side. */
private fun DrawScope.levelCross(r: Float, bx: Float, by: Float, bubbleColor: Color, line: Color) {
    val c = center
    val ring = r * 0.34f
    val dot = r * 0.07f
    val w = 1.2.dp.toPx()
    drawCircle(line, ring, c, style = Stroke(w))
    drawCircle(line, dot * 1.25f, c, style = Stroke(w))
    drawLine(line, Offset(c.x - ring, c.y), Offset(c.x + ring, c.y), strokeWidth = w)
    drawLine(line, Offset(c.x, c.y - ring), Offset(c.x, c.y + ring), strokeWidth = w)
    val at = Offset(c.x + bx * (ring - dot), c.y + by * (ring - dot))
    drawCircle(bubbleColor.copy(alpha = 0.35f), dot, at)
    drawCircle(bubbleColor, dot, at, style = Stroke(2.dp.toPx()))
}

/** Radius (share of the dial's) of the lock's dot and the deviation arc: the middle of the ring of marks. */
private const val ARC = 0.81f

/** Text centred on the vertical through the dial's centre, its middle at [y] (the canvas is turned around it first). */
private fun DrawScope.centred(layout: TextLayoutResult, color: Color, y: Float) =
    drawText(layout, color, Offset(center.x - layout.size.width / 2f, y - layout.size.height / 2f))
