package com.zirakusa.brujula.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.Alignment
import com.zirakusa.brujula.data.Eye
import com.zirakusa.brujula.data.Pose
import com.zirakusa.brujula.data.Scene
import com.zirakusa.brujula.data.Tilt
import com.zirakusa.brujula.data.Vec3
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import kotlin.math.abs

/**
 * The scene of «Alineación»: the compass ring on the ground (turns with the heading), the white object floating over it
 * (leans with the phone), the outline it must fit (flat, at the locked heading) and the arrow of the shorter turn. Heading
 * and tilt are read while drawing, so moving the phone repaints this and recomposes nothing.
 */
@Composable fun AlignmentScene(state: CompassState, modifier: Modifier = Modifier) {
    val aligned = state.guidance?.aligned == true
    // Follows the phone's «animations off»: then it changes at once.
    val glow by animateFloatAsState(if (aligned) 1f else 0f, tween(260), label = "glow")
    val measurer = rememberTextMeasurer()
    val letters = listOf(R.string.letter_n, R.string.letter_e, R.string.letter_s, R.string.letter_w).map { stringResource(it) }
    val layouts = remember(measurer, letters) { letters.map { measurer.measure(it, TextStyle(fontFamily = CompassFonts.Label, fontSize = 21.sp)) } }
    val c = CompassColors
    val status = lerp(c.Pending, c.Guide, glow)
    val label = stringResource(R.string.align_scene)
    val eye = remember { Eye() }
    Canvas(modifier.semantics { contentDescription = label }) {
        val tilt = state.drawnTilt ?: Tilt(0f, 0f, 1f)
        val heading = state.drawnShown
        val goal = state.lockedShown
        val unit = minOf(size.width / 2.64f, size.height / 2.62f)
        val stage = Stage(eye, Offset(center.x, center.y + unit * 0.02f), unit)
        val pose = Pose.of(tilt)
        val turn = goal?.let { Alignment.turn(heading, it) }
        ring(stage, layouts, heading, goal, status)
        // The very number of the words, so both always say the same side.
        state.guidance?.takeIf { it.needsTurn }?.turn?.let { turnArrow(stage, it.toFloat(), c.Pending) }
        slabShadow(stage, pose, Scene.HEIGHT, Color.Black.copy(alpha = if (c.isLight) 0.26f else 0.62f))
        val frame = Scene.outline(OUTLINE).map { it.turned((turn ?: 0f).toDouble()) + Vec3(0.0, 0.0, Scene.HEIGHT) }
        // It shines when it fits: wide faint strokes under the line.
        if (glow > 0f) stage.path(frame).let { p -> for (i in 1..GLOW) drawPath(p, status.copy(alpha = (if (c.isLight) 0.032f else 0.055f) * glow), style = Stroke(2.6.dp.toPx() * (1f + i * 0.95f), join = StrokeJoin.Round)) }
        outline(stage, frame, status) { true }
        slab(stage, pose, Scene.HEIGHT, status, c.Shade)
        // The parts of the outline on the eye's side of the object go over it.
        val up = pose.turn(Vec3(0.0, 0.0, 1.0)); val middle = Vec3(0.0, 0.0, Scene.HEIGHT)
        val mine = (up dot (eye.position - middle)) > 0
        outline(stage, frame, status) { p -> val side = up dot (p - middle); abs(side) > 0.02 && side > 0 == mine }
    }
}

/** The disc with its marks (every 10°, longer every 30°), the letters standing on it and the fixed line of straight ahead. */
private fun DrawScope.ring(stage: Stage, letters: List<TextLayoutResult>, heading: Float, goal: Float?, status: Color) {
    val c = CompassColors
    fun disc(r: Double, z: Double = 0.0) = stage.path((0 until 90).map { Scene.around(it * 4.0, r, z) })
    val far = stage.at(Scene.around(0.0)); val near = stage.at(Scene.around(180.0))
    drawPath(disc(1.0, -0.05), lerp(c.GroundFar, Color.Black, if (c.isLight) 0.12f else 0.45f))      // its thickness
    drawPath(disc(1.0), Brush.verticalGradient(listOf(c.GroundFar, c.Ground), far.y, near.y))
    drawPath(disc(1.0), c.Tick.copy(alpha = 0.55f), style = Stroke(1.dp.toPx()))
    drawPath(disc(0.80), c.Tick.copy(alpha = 0.28f), style = Stroke(1.dp.toPx()))
    for (deg in 0 until 360 step 10) {
        val long = deg % 30 == 0
        val out = Scene.onRing(deg.toFloat(), heading, 0.965); val scale = stage.scale(out)
        drawLine((if (long) c.Text else c.Tick).copy(alpha = ((scale - 0.62f) * 1.7f).coerceIn(0.35f, 1f)), stage.at(out),
            stage.at(Scene.onRing(deg.toFloat(), heading, if (long) 0.85 else 0.90)), strokeWidth = (if (long) 2.4f else 1.4f).dp.toPx() * scale, cap = StrokeCap.Round)
    }
    letters.forEachIndexed { i, layout ->
        val spot = Scene.onRing(i * 90f, heading, 1.25); val at = stage.at(spot)
        scale(stage.scale(spot) * 1.05f, at) {
            drawText(layout, if (i == 0) c.Accent else c.Text, Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f))
        }
    }
    goal?.let {
        val at = Scene.onRing(it, heading, 0.905)
        drawPath(stage.path((0 until 20).map { i -> at + Scene.around(i * 18.0, 0.042) }), status)
    }
    // Straight ahead: where the phone points.
    drawPath(stage.path(listOf(Scene.around(0.0, 0.93), Scene.around(-3.6, 1.055), Scene.around(3.6, 1.055))), c.Accent)
}

/** The flat outline to fit, from above or below the object. Only the sides [show] says are drawn. */
private fun DrawScope.outline(stage: Stage, points: List<Vec3>, color: Color, show: (Vec3) -> Boolean) {
    points.indices.forEach { i ->
        val a = points[i]; val b = points[(i + 1) % points.size]
        // Long sides in pieces, so each one can pass over or under the object.
        val pieces = if ((b - a).length > 0.15) 12 else 1
        for (k in 0 until pieces) {
            val p = a + (b - a) * (k / pieces.toDouble()); val q = a + (b - a) * ((k + 1) / pieces.toDouble())
            if (!show((p + q) * 0.5)) continue
            val from = stage.at(p); val to = stage.at(q); val w = 2.6.dp.toPx() * stage.scale(p)
            drawLine(color, from, to, w, StrokeCap.Round)
        }
    }
}

/** A curved arrow lying on the disc, on the side to turn to, longer the more there is left. */
private fun DrawScope.turnArrow(stage: Stage, turn: Float, color: Color) {
    val side = if (turn > 0) 1 else -1
    val sweep = 34.0 + abs(turn) / 180.0 * 74.0
    val start = 40.0; val r = 0.69; val steps = 28
    fun rim(k: Double, out: Double) = Scene.around(side * (start + sweep * k), r + out, 0.005)
    val half = { k: Double -> 0.012 + 0.030 * k }
    val body = (0..steps).map { rim(it / steps.toDouble(), half(it / steps.toDouble())) } + (steps downTo 0).map { rim(it / steps.toDouble(), -half(it / steps.toDouble())) }
    val from = stage.at(rim(0.0, 0.0)); val to = stage.at(rim(1.0, 0.0))
    drawPath(stage.path(body), Brush.linearGradient(listOf(color.copy(alpha = 0.10f), color), from, to))
    val end = side * (start + sweep)
    val head = stage.path(listOf(Scene.around(end - side * 1.0, r + 0.115, 0.005), Scene.around(end + side * 15.0, r, 0.005), Scene.around(end - side * 1.0, r - 0.115, 0.005)))
    drawPath(head, color); drawPath(head, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
}

/** How much bigger than the object its outline is. */
private const val OUTLINE = 0.075
private const val GLOW = 11
