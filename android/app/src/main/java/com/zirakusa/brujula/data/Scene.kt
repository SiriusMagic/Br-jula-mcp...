package com.zirakusa.brujula.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A point or direction in the scene of «Alineación»: [x] to the right, [y] ahead (away from the eye, where the phone
 * points) and [z] up. The ring's radius is 1.
 */
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec3(x * k, y * k, z * k)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val length get() = sqrt(this dot this)
    fun unit() = length.let { if (it < 1e-9) this else this * (1 / it) }
    /** Turned [degrees] clockwise seen from above, like a heading. */
    fun turned(degrees: Double): Vec3 {
        val a = degrees * PI / 180
        return Vec3(x * cos(a) + y * sin(a), y * cos(a) - x * sin(a), z)
    }
}

/**
 * How the phone is held, as a rotation from its own axes (right, top, out of the glass) to the scene's. It is the shortest
 * one that puts «up» where the sensors say, so the object leans exactly as the phone does and goes on pointing ahead.
 */
class Pose private constructor(private val axis: Vec3, private val c: Double) {
    fun turn(v: Vec3): Vec3 = if (c < -0.9999) Vec3(v.x, -v.y, -v.z)                      // face down: turned over its side
        else v * c + (axis cross v) + axis * ((axis dot v) / (1 + c))

    companion object {
        fun of(t: Tilt): Pose {
            val up = Vec3(t.x.toDouble(), t.y.toDouble(), t.z.toDouble()).unit().takeIf { it.length > 0.5 } ?: Vec3(0.0, 0.0, 1.0)
            return Pose(up cross Vec3(0.0, 0.0, 1.0), up.z)
        }
    }
}

/** The eye: behind and above, looking at [focus] from [distance], [elevation] degrees over the ground. */
class Eye(elevation: Double = 48.0, private val distance: Double = 3.9, private val focus: Vec3 = Vec3(0.0, 0.0, 0.12)) {
    private val e = elevation * PI / 180
    private val ahead = Vec3(0.0, cos(e), -sin(e))
    private val over = Vec3(0.0, sin(e), cos(e))
    val position = focus - ahead * distance

    /** Where it is seen ([x] right, [y] down, as drawn; the ring is about 1 wide each way) and how much closer things grow. */
    data class Spot(val x: Double, val y: Double, val scale: Double)

    fun see(p: Vec3): Spot {
        val r = p - focus
        val scale = distance / (distance + (r dot ahead)).coerceAtLeast(0.2)
        return Spot(r.x * scale, -(r dot over) * scale, scale)
    }

    /** Whether a face at [p] looking towards [normal] shows. */
    fun faces(p: Vec3, normal: Vec3) = (normal dot (position - p)) > 0
}

/** Shapes of the scene: the compass ring on the ground and the white slab that stands for the phone. */
object Scene {
    const val HALF_WIDTH = 0.36
    const val HALF_LENGTH = 0.60
    const val HALF_THICK = 0.06
    const val CORNER = 0.13
    /** How high over the ring the object floats. */
    const val HEIGHT = 0.36

    /** A direction ([bearing]) on the ring for a phone pointing at [heading]: straight ahead is the far side. */
    fun onRing(bearing: Float, heading: Float, radius: Double = 1.0, z: Double = 0.0) = around(Angles.diff(heading, bearing).toDouble(), radius, z)

    /** [degrees] clockwise from straight ahead. */
    fun around(degrees: Double, radius: Double = 1.0, z: Double = 0.0) = Vec3(0.0, radius, z).turned(degrees)

    /** A rectangle with round corners in its own plane, clockwise from the front left; [grow] makes it bigger (or smaller). */
    fun outline(grow: Double = 0.0, z: Double = 0.0, steps: Int = 10): List<Vec3> {
        val w = HALF_WIDTH + grow; val l = HALF_LENGTH + grow; val r = (CORNER + grow).coerceAtLeast(0.02)
        return listOf(Triple(-w + r, l - r, 180), Triple(w - r, l - r, 90), Triple(w - r, -l + r, 0), Triple(-w + r, -l + r, -90)).flatMap { (cx, cy, from) ->
            (0 until steps).map { i -> val a = (from - 90.0 * i / (steps - 1)) * PI / 180; Vec3(cx + r * cos(a), cy + r * sin(a), z) }
        }
    }

    /** One strip of the slab's rim, already placed, with where it looks. */
    class Strip(val corners: List<Vec3>, val normal: Vec3)

    /** How the rim is rounded: (smaller by, height) from the bottom face to the top one. */
    private val rim = listOf(0.034 to -1.0, 0.017 to -0.84, 0.005 to -0.58, 0.0 to -0.25, 0.0 to 0.25, 0.005 to 0.58, 0.017 to 0.84, 0.034 to 1.0)
    /** The flat top and bottom faces are this much smaller than the whole. */
    const val FACE = 0.034

    fun rim(place: (Vec3) -> Vec3): List<Strip> {
        val layers = rim.map { (inset, h) -> outline(-inset, h * HALF_THICK).map(place) }
        return layers.zipWithNext().flatMap { (low, high) ->
            low.indices.map { i ->
                val j = (i + 1) % low.size
                Strip(listOf(low[i], low[j], high[j], high[i]), ((high[j] - low[i]) cross (low[j] - high[i])).unit())
            }
        }
    }
}
