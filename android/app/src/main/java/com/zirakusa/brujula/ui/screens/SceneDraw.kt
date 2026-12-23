package com.zirakusa.brujula.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.zirakusa.brujula.data.Eye
import com.zirakusa.brujula.data.Pose
import com.zirakusa.brujula.data.Scene
import com.zirakusa.brujula.data.Vec3
import kotlin.math.pow

/** A scene point on the canvas: [middle] is where the ring's centre goes and [unit] how many pixels its radius takes. */
class Stage(val eye: Eye, private val middle: Offset, private val unit: Float) {
    fun at(p: Vec3): Offset = eye.see(p).let { Offset(middle.x + (it.x * unit).toFloat(), middle.y + (it.y * unit).toFloat()) }
    fun scale(p: Vec3) = eye.see(p).scale.toFloat()
    fun path(points: List<Vec3>, close: Boolean = true) = Path().apply {
        points.forEachIndexed { i, p -> at(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        if (close) close()
    }
}

/** Where the light comes from: high, from the left and a little from behind the eye. */
private val light = Vec3(-0.42, -0.30, 0.86).unit()

/** A white surface looking towards [normal]: full white facing the light, [shade] away from it. */
private fun lit(normal: Vec3, shade: Color): Color {
    val k = ((normal dot light) * 0.62 + 0.40).coerceIn(0.0, 1.0).pow(0.8)
    return lerp(shade, Color.White, k.toFloat())
}

/** The soft shadow the slab leaves on the ring, spread wider the higher each part is. */
fun DrawScope.slabShadow(stage: Stage, pose: Pose, height: Double, color: Color) {
    val around = Scene.outline().map { pose.turn(it) + Vec3(0.0, 0.0, height) }
        .map { p -> val drop = p.z.coerceAtLeast(0.0); Vec3(p.x - light.x / light.z * drop * 0.55, p.y - light.y / light.z * drop * 0.55, 0.0) }
    val centre = around.reduce(Vec3::plus) * (1.0 / around.size)
    for (i in 0 until SOFT) {
        val k = 1.24 - 0.60 * i / (SOFT - 1)
        drawPath(stage.path(around.map { centre + (it - centre) * k }), color.copy(alpha = color.alpha / SOFT * 1.35f))
    }
}

/**
 * The white slab that stands for the phone: rounded rim, a face that catches the light, the thin line of its screen and
 * an arrow for where it points ([mark] colour). Its own shape; nothing is loaded, it is all worked out here.
 */
fun DrawScope.slab(stage: Stage, pose: Pose, height: Double, mark: Color, shade: Color, detail: Boolean = true) {
    fun place(p: Vec3) = pose.turn(p) + Vec3(0.0, 0.0, height)
    val seam = Stroke(1.dp.toPx(), join = StrokeJoin.Round)
    Scene.rim(::place).forEach { s ->
        if (stage.eye.faces(s.corners[0], s.normal)) stage.path(s.corners).let { val c = lit(s.normal, shade); drawPath(it, c); drawPath(it, c, style = seam) }
    }
    val up = pose.turn(Vec3(0.0, 0.0, 1.0))
    val front = stage.eye.faces(place(Vec3(0.0, 0.0, Scene.HALF_THICK)), up)
    val z = if (front) Scene.HALF_THICK else -Scene.HALF_THICK
    val base = lit(if (front) up else up * -1.0, shade)
    val face = stage.path(Scene.outline(-Scene.FACE, z).map(::place))
    // From the corner nearer the light to the opposite one: a hint of roundness on a flat face.
    val from = stage.at(place(Vec3(-Scene.HALF_WIDTH, Scene.HALF_LENGTH, z))); val to = stage.at(place(Vec3(Scene.HALF_WIDTH, -Scene.HALF_LENGTH, z)))
    drawPath(face, Brush.linearGradient(listOf(lerp(base, Color.White, 0.65f), base, lerp(base, shade, 0.16f)), from, to))
    if (!front) { drawPath(stage.path(circle(0.075, 0.42, z).map(::place)), lerp(base, shade, 0.45f)); return }
    if (detail) screen(stage, ::place, up, z, base, shade, from, to)
    // Where it points.
    val tip = 0.36; val w = 0.105; val h = 0.13
    val arrow = stage.path(listOf(Vec3(0.0, tip, z), Vec3(w, tip - h, z), Vec3(0.0, tip - h * 0.66, z), Vec3(-w, tip - h, z)).map(::place))
    drawPath(arrow, mark); drawPath(arrow, mark, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
}

/** The phone's screen on the slab: a sheet of slightly cooler white, its line, and a sheen that slides as the phone leans. */
private fun DrawScope.screen(stage: Stage, place: (Vec3) -> Vec3, up: Vec3, z: Double, base: Color, shade: Color, from: Offset, to: Offset) {
    val screen = stage.path(Scene.outline(-0.075, z).map(place))
    drawPath(screen, Brush.linearGradient(listOf(lerp(base, shade, 0.05f), lerp(base, shade, 0.20f)), from, to))
    drawPath(screen, lerp(base, shade, 0.42f), style = Stroke(1.dp.toPx()))
    val slide = (up.x * 1.4 + up.y * 0.9).coerceIn(-0.7, 0.7)
    val inside = Scene.HALF_WIDTH - 0.075
    val sheen = listOf(-inside to 0.10 + slide * 0.5, -inside to 0.30 + slide * 0.5, inside to 0.52 + slide * 0.5, inside to 0.24 + slide * 0.5)
        .map { (x, y) -> place(Vec3(x, y.coerceIn(-0.44, 0.44), z)) }
    drawPath(stage.path(sheen), Color.White.copy(alpha = 0.38f))
}

private fun circle(r: Double, y: Double, z: Double) = (0 until 24).map { Scene.around(it * 15.0, r, z) + Vec3(0.0, y, 0.0) }

private const val SOFT = 26
