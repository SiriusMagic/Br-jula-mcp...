package com.zirakusa.brujula.data

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign

/** How much of the way to go in [dt] seconds with time constant [tau]: the same result at 15, 50 or 200 readings a second. */
private fun share(dt: Double, tau: Double) = 1.0 - exp(-dt / tau)

private fun wrap(d: Double) = ((d % 360.0) + 360.0) % 360.0
private fun turn(from: Double, to: Double): Double { val d = wrap(to - from); return if (d > 180.0) d - 360.0 else d }

/**
 * Smooths the heading by time, not by reading, and adapts: at rest it averages for up to [REST] seconds (the dial stands
 * still), and as soon as the phone really turns it follows within hundredths of a second. «Really turns» is told from noise
 * by the size of the error and by a short average of it, which noise keeps near zero and a turn does not. It always goes
 * the short way round (359° → 1° is 2°). [rate] says how fast it is turning, so the drawing can move between readings.
 */
class HeadingFilter {
    /** What to show, 0 ≤ d < 360; null before the first reading. */
    var value: Float? = null; private set
    /** Degrees per second, clockwise positive; 0 at rest. */
    var rate = 0f; private set

    private var centre = 0.0
    private var out = 0.0
    private var speed = 0.0
    private var bias = 0.0
    private var still = 0.0
    private var last = 0L

    /** [nanos] is when the sensor measured it (event.timestamp). */
    fun update(target: Float, nanos: Long): Float {
        val dt = (nanos - last) / 1e9
        if (value == null || dt > GAP) return jump(target, nanos)
        if (dt <= 0.0) return value!!
        last = nanos
        val error = turn(centre, target.toDouble())
        bias += share(dt, 0.12) * (error - bias)
        // 0: only noise; 1: a real turn.
        val moving = (maxOf(abs(error) - 1.5, (abs(bias) - 0.9) * 2) / 2.5).coerceIn(0.0, 1.0)
        still = (still + dt) * (1 - moving)
        val calm = still.coerceIn(0.05, REST)
        val go = share(dt, calm * (FAST / calm).pow(moving))
        centre = wrap(centre + go * error); bias -= go * bias
        val before = out
        val off = turn(out, centre)
        // At rest the last bit of trembling is dropped: what is shown only moves once it is more than [SLACK] away.
        if (moving >= 1.0) out = centre else if (abs(off) > SLACK) out = wrap(out + off - SLACK * sign(off))
        val now = turn(before, out) / dt
        speed = if (abs(now) < abs(speed) || now * speed < 0) now else speed + share(dt, 0.03) * (now - speed)
        if (abs(speed) < 20) speed = 0.0
        rate = speed.toFloat()
        return Angles.wrap(out.toFloat()).also { value = it }
    }

    private fun jump(target: Float, nanos: Long): Float {
        centre = wrap(target.toDouble()); out = centre; bias = 0.0; still = 0.0; speed = 0.0; rate = 0f; last = nanos
        return Angles.wrap(target).also { value = it }
    }

    fun reset() { value = null; rate = 0f }

    private companion object {
        const val REST = 1.5
        const val FAST = 0.012
        const val SLACK = 0.3
        /** The sensor was off this long (seconds): start again from the new reading. */
        const val GAP = 0.5
    }
}

/**
 * What is drawn on each frame: between two readings it goes on turning at the measured speed (never more than [LEAD]
 * degrees ahead, so a sudden stop does not swing past), and eases the last bit so a slow sensor does not show steps.
 */
class HeadingGlide {
    private var goal = 0.0
    private var rate = 0.0
    private var at = 0L
    private var drawn: Double? = null
    private var last = 0L

    /** A new reading, with its speed (degrees per second) and when it arrived, on the frames' clock. */
    fun reading(degrees: Float, rate: Float, nanos: Long) { goal = degrees.toDouble(); this.rate = rate.toDouble(); at = nanos }

    fun frame(nanos: Long): Float {
        val age = ((nanos - at) / 1e9).coerceIn(0.0, 0.1)
        val target = goal + if (rate == 0.0) 0.0 else (rate * (age + EASE)).coerceIn(-LEAD, LEAD)
        val from = drawn ?: target
        val next = wrap(from + share(((nanos - last) / 1e9).coerceIn(0.0, 0.05), EASE) * turn(from, target))
        last = nanos
        drawn = if (abs(turn(next, target)) < 0.02) wrap(target) else next
        return Angles.wrap(drawn!!.toFloat())
    }

    /** Nothing left to move: no more frames are needed until the next reading. */
    val settled get() = rate == 0.0 && drawn?.let { abs(turn(it, goal)) < 0.02 } == true

    private companion object {
        const val EASE = 0.02
        const val LEAD = 9.0
    }
}

/** The drawn tilt: eases to the measured one so a slow sensor does not show steps. */
class TiltGlide {
    private var goal: Tilt? = null
    private var drawn: Tilt? = null
    private var last = 0L

    fun reading(t: Tilt) { goal = t; if (drawn == null) drawn = t }

    fun frame(nanos: Long): Tilt? {
        val to = goal ?: return null
        val from = drawn ?: to
        val go = share(((nanos - last) / 1e9).coerceIn(0.0, 0.05), 0.03).toFloat()
        last = nanos
        val next = Tilt(from.x + go * (to.x - from.x), from.y + go * (to.y - from.y), from.z + go * (to.z - from.z))
        drawn = if (next.near(to)) to else next
        return drawn
    }

    val settled get() = drawn == goal
}

/**
 * Which way the phone points, flat or upright. Flat it is where the top of the screen points; upright (in front of the
 * eyes) that points at the sky, so it is where the back of the phone looks. Between [FLAT] and [UPRIGHT] degrees of tilt it
 * goes from one to the other with the tilt itself, so a still phone always gives a still heading.
 */
class HeadingAxis {
    /** What the change adds to where the top of the screen points. */
    private var apart = 0.0

    /** From a 3×3 rotation matrix by rows (screen axes to east, north, up) to degrees clockwise from north. */
    fun update(m: FloatArray): Float {
        // How far the top of the screen points up (1) or down (-1).
        val top = m[7].toDouble()
        val share = ((Math.toDegrees(asin(abs(top).coerceAtMost(1.0))) - FLAT) / (UPRIGHT - FLAT)).coerceIn(0.0, 1.0)
        // Upright, the back of the phone looks ahead; hanging upside down (an arm by the side), it is the screen that does.
        val side = if (top >= 0) -1.0 else 1.0
        val flat = hypot(m[1], m[4]).coerceAtLeast(1e-6f); val upright = hypot(m[2], m[5]).coerceAtLeast(1e-6f)
        val east = (1 - share) * m[1] / flat + share * side * m[2] / upright
        val north = (1 - share) * m[4] / flat + share * side * m[5] / upright
        val ahead = Math.toDegrees(atan2(m[1], m[4]).toDouble())
        // Seen from below the two are nearly opposite and halfway they cancel out: there the difference stays as it was.
        if (hypot(east, north) > UNCLEAR) apart = turn(ahead, Math.toDegrees(atan2(east, north)))
        return Angles.wrap((ahead + apart).toFloat())
    }

    fun reset() { apart = 0.0 }

    private companion object {
        const val FLAT = 40.0
        const val UPRIGHT = 55.0
        const val UNCLEAR = 0.5
    }
}

/**
 * How far the body has turned about the vertical since the first reading, for «Giro»: of the whole rotation from that first
 * pose, only its part around «up». Raising, lowering or leaning the phone adds nothing, whatever the pose it began in.
 */
class BodyTurn {
    private var start: FloatArray? = null
    private var held = 0f
    private val filter = HeadingFilter()

    /** [m] is a 3×3 rotation matrix by rows (phone axes to world, up last). Degrees 0–360, clockwise from the start. */
    fun update(m: FloatArray, nanos: Long): Float {
        val s = start ?: m.copyOf(9).also { start = it }
        // Four entries of m·sᵀ, the rotation since the start in the world's axes.
        fun entry(row: Int, column: Int) = (0..2).sumOf { m[row * 3 + it].toDouble() * s[column * 3 + it] }
        val sine = entry(0, 1) - entry(1, 0); val cosine = entry(0, 0) + entry(1, 1)
        // Turned over (half a turn of tilt from the start) there is no way to tell: near it, the last value stays.
        if (hypot(sine, cosine) > UNCLEAR) held = Angles.wrap(Math.toDegrees(atan2(sine, cosine)).toFloat())
        return filter.update(held, nanos)
    }

    /** The next reading is the new start. */
    fun reset() { start = null; held = 0f; filter.reset() }

    /** 1 + cos(tilt from the start): below this it is more than about 160° away. */
    private companion object { const val UNCLEAR = 0.06 }
}

/** Smooths a raw three-axis reading by time ([tau] seconds), whatever the sensor's pace. */
class VectorFilter(private val tau: Double) {
    val value = FloatArray(3)
    var ready = false; private set
    private var last = 0L

    fun update(input: FloatArray, nanos: Long): FloatArray {
        val dt = (nanos - last) / 1e9
        val go = if (!ready || dt > 0.5) 1f else share(dt.coerceAtLeast(0.0), tau).toFloat()
        for (i in 0..2) value[i] += go * (input[i] - value[i])
        ready = true; last = nanos
        return value
    }

    fun reset() { ready = false }
}
