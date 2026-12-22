package com.zirakusa.brujula.data

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How far the phone has turned away from a locked heading. [degrees] is signed, in (-180, 180]: positive when the phone
 * now points clockwise (to the right) of the lock. The side is «on course» while it stays within [ON_COURSE] degrees.
 */
data class Deviation(val degrees: Float) {
    enum class Side(val key: String) { LEFT("left"), RIGHT("right"), ON_COURSE("on_course") }

    /** Whole degrees off the lock, 0–180, as the screen shows it. */
    val whole get() = abs(degrees).roundToInt()
    val side get() = when { abs(degrees) <= ON_COURSE -> Side.ON_COURSE; degrees > 0 -> Side.RIGHT; else -> Side.LEFT }

    companion object {
        const val ON_COURSE = 2f

        /** From the locked heading to the current one, both in the same frame (crosses north the short way: 350° → 10° is +20°). */
        fun of(locked: Float, current: Float) = Deviation(Angles.diff(locked, current))
    }
}

/**
 * The phone's tilt from where «up» (gravity reversed) points in the screen's axes: [x] to the right, [y] to the top of
 * the screen, [z] out of the glass. Lying face up on a table it is (0, 0, 1).
 */
data class Tilt(val x: Float, val y: Float, val z: Float) {
    private val norm get() = sqrt(x * x + y * y + z * z).takeIf { it > 1e-6f } ?: 1f

    /** Degrees the right edge is higher than the left (positive) when flat-ish. */
    val roll get() = Math.toDegrees(atan2(x.toDouble(), z.toDouble())).toFloat()
    /** Degrees the top edge is higher than the bottom (positive) when flat-ish. */
    val pitch get() = Math.toDegrees(atan2(y.toDouble(), z.toDouble())).toFloat()
    /** Degrees away from lying flat, 0–180. */
    val fromFlat get() = Math.toDegrees(acos((z / norm).coerceIn(-1f, 1f).toDouble())).toFloat()
    /** Held upright (like a spirit level on a shelf): more than 45° from flat. */
    val upright get() = fromFlat > 45f
    /**
     * Upright: how far the screen's bottom edge is from horizontal, signed (positive: the right end is higher). Small when
     * the phone stands on its long or short side.
     */
    val edge: Float get() {
        val a = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
        // Nearest of the four sides it can stand on (0°, ±90°, 180°).
        return Angles.diff(((a / 90f).roundToInt() * 90f), a)
    }

    /** The error the level shows: the edge when upright, else the tilt from flat. */
    val error get() = if (upright) abs(edge) else fromFlat
    /** Level within [LEVEL] degrees: the compass reads best like this (lying flat), the bubble turns green. */
    val level get() = error <= LEVEL

    /**
     * Where the bubble sits in a round level, from -1 to 1 on each axis (screen axes, y down as drawn): it floats to the
     * higher side and reaches the rim at [FULL] degrees.
     */
    val bubble: Pair<Float, Float> get() {
        var bx = (roll / FULL).coerceIn(-1f, 1f)
        var by = (-pitch / FULL).coerceIn(-1f, 1f)
        val r = sqrt(bx * bx + by * by)
        if (r > 1f) { bx /= r; by /= r }
        return (bx + 0f) to (by + 0f)   // never -0.0
    }

    /** Upright: where the bubble sits in a straight tube, -1 (left end) to 1 (right end); it floats to the higher end. */
    val bar get() = (edge / FULL).coerceIn(-1f, 1f)

    companion object {
        const val LEVEL = 1.5f
        const val FULL = 20f

        /**
         * From the accelerometer (phone axes; at rest it reads «up» times g) to the screen's axes, for the screen's
         * rotation in quarter turns (Surface.ROTATION_0…270 = 0…3). Only the accelerometer is needed: no magnetometer.
         */
        fun fromDevice(x: Float, y: Float, z: Float, rotation: Int) = when (rotation) {
            1 -> Tilt(y, -x, z)
            2 -> Tilt(-x, -y, z)
            3 -> Tilt(-y, x, z)
            else -> Tilt(x, y, z)
        }
    }
}

/** Air pressure (hPa) to an estimated altitude with the standard barometric formula (International Standard Atmosphere). */
object Barometer {
    /** Mean sea-level pressure of the standard atmosphere; the real one changes with the weather (±30 hPa). */
    const val SEA_LEVEL_HPA = 1013.25f

    /** Readings outside this range are not air pressure on the Earth's surface (a broken or absent sensor). */
    fun valid(hpa: Float) = hpa in 300f..1100f

    /** h = 44330 × (1 − (p / p₀)^(1 / 5.255)) metres; same as Android's SensorManager.getAltitude. */
    fun altitude(hpa: Float, seaLevel: Float = SEA_LEVEL_HPA): Float =
        (44330.0 * (1.0 - (hpa / seaLevel).toDouble().pow(1.0 / 5.255))).toFloat()
}

/**
 * The optional tick every 30°: fires once when the heading enters within [window] degrees of a multiple of [step], and
 * only again after leaving it by more than [window] + [margin] (so shaking on the edge does not buzz again and again).
 */
class TickDetector(private val step: Float = 30f, private val window: Float = 1f, private val margin: Float = 2f) {
    private var last: Int? = null

    fun update(degrees: Float): Boolean {
        val mark = ((Angles.wrap(degrees) / step).roundToInt() * step.toInt()) % 360
        val off = abs(Angles.diff(mark.toFloat(), degrees))
        if (off <= window && last != mark) { last = mark; return true }
        if (last != null && abs(Angles.diff(last!!.toFloat(), degrees)) > window + margin) last = null
        return false
    }

    fun reset() { last = null }
}

/** The big layout for wide screens: landscape or at least [WIDE_DP] wide (tablets, unfolded phones). */
object ScreenShape {
    const val WIDE_DP = 600
    fun wide(widthDp: Int, landscape: Boolean) = landscape || widthDp >= WIDE_DP
}
