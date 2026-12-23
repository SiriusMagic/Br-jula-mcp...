package com.zirakusa.brujula

import com.zirakusa.brujula.data.Angles
import com.zirakusa.brujula.data.HeadingAxis
import com.zirakusa.brujula.data.HeadingFilter
import com.zirakusa.brujula.data.HeadingGlide
import com.zirakusa.brujula.data.VectorFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The movement, on made-up signals at 50 and 15 readings a second: what is measured is what is DRAWN on each frame of a
 * 60 Hz screen, against where the phone really points at that instant. The 1.0.0 filter runs beside it for comparison.
 */
class MotionTest {
    private class Frame(val t: Double, val shown: Float, val real: Float)

    /** Plays [real] (degrees by second) with uniform [noise]; [seed] also shifts the readings against the frames. */
    private fun play(hz: Int, seconds: Double, noise: Double = 0.0, seed: Int = 1, old: Boolean = false, real: (Double) -> Double): List<Frame> {
        val random = Random(seed)
        val phase = random.nextDouble() / hz
        val filter = HeadingFilter(); val glide = HeadingGlide()
        var before: Float? = null                                                          // 1.0.0: 15 % of the way on each reading
        val frames = mutableListOf<Frame>()
        var n = 0
        for (i in 0 until (seconds * 60).toInt()) {
            val t = 0.1 + i / 60.0
            while (n.toDouble() / hz + phase <= t) {
                val at = n++.toDouble() / hz + phase
                val read = Angles.wrap((real(at) + (random.nextDouble() * 2 - 1) * noise).toFloat())
                before = before?.let { val d = Angles.diff(it, read); if (abs(d) < 0.2f) it else Angles.wrap(it + 0.15f * d) } ?: read
                val nanos = (at * 1e9).toLong() + 1
                glide.reading(filter.update(read, nanos), filter.rate, nanos)
            }
            frames += Frame(t, if (old) before!! else glide.frame((t * 1e9).toLong() + 1), Angles.wrap(real(t).toFloat()))
        }
        return frames
    }
    private val seeds = 1..20

    private fun lag(hz: Int, noise: Double, old: Boolean = false) = seeds.maxOf { s ->
        play(hz, 4.0, noise, s, old) { 180 * it }.filter { it.t > 1 }.maxOf { abs(Angles.diff(it.shown, it.real)) } }

    /** Seconds after the end of a 90° turn (lasting [turn]) until what is drawn stays within 2° for good. */
    private fun settle(hz: Int, turn: Double, noise: Double, old: Boolean = false) = seeds.maxOf { s ->
        val end = 1 + turn
        (play(hz, 4.0, noise, s, old) { 300 + 90 * ((it - 1) / turn).coerceIn(0.0, 1.0) }
            .lastOrNull { it.t > end && abs(Angles.diff(it.shown, 30f)) > 2 }?.t ?: end) - end }

    private fun trembling(hz: Int, old: Boolean = false) = seeds.maxOf { s ->
        val off = play(hz, 10.0, 1.0, s, old) { 0.0 }.filter { it.t > 1 }.map { Angles.diff(0f, it.shown) }
        off.max() - off.min() }

    @Test fun steadyTurnBarelyLags() {
        for (hz in listOf(50, 15)) for (noise in listOf(0.0, 1.0)) {
            val now = lag(hz, noise)
            println("MOTION lag 180°/s ${hz}Hz noise±$noise: new %.1f° old %.1f°".format(now, lag(hz, noise, old = true)))
            assertTrue("$now", now < 8f)
        }
    }

    @Test fun suddenTurnSettlesInAQuarterOfASecond() {
        for (hz in listOf(50, 15)) for (turn in listOf(0.001, 0.25, 0.5)) for (noise in listOf(0.0, 1.0)) {
            val now = settle(hz, turn, noise)
            println("MOTION settle 90° in ${turn}s ${hz}Hz noise±$noise: new %.0f ms old %.0f ms".format(now * 1000, settle(hz, turn, noise, old = true) * 1000))
            assertTrue("$now", now <= 0.25)
        }
    }

    /** A stop must not swing far past: the drawing never runs more than 9° ahead of a reading. */
    @Test fun aStopDoesNotSwingPast() {
        for (hz in listOf(50, 15)) {
            val past = seeds.maxOf { s -> play(hz, 3.0, 0.0, s) { 300 + 90 * ((it - 1) / 0.25).coerceIn(0.0, 1.0) }.filter { it.t > 1.25 }
                .maxOf { Angles.diff(30f, it.shown) } }
            println("MOTION overshoot ${hz}Hz: %.1f°".format(past))
            assertTrue("$past", past < 10f)
        }
    }

    @Test fun atRestNoiseIsNotSeen() {
        for (hz in listOf(50, 15)) {
            val now = trembling(hz)
            println("MOTION at rest ±1° ${hz}Hz: new %.2f° old %.2f° (highest to lowest)".format(now, trembling(hz, old = true)))
            assertTrue("$now", now < 0.5f)
        }
    }

    /** A slow turn is not mistaken for noise. */
    @Test fun slowTurnsAreFollowed() {
        for (hz in listOf(50, 15)) for (speed in listOf(5.0, 20.0)) {
            val off = seeds.maxOf { s -> play(hz, 6.0, 1.0, s) { speed * it }.filter { it.t > 1 }.maxOf { abs(Angles.diff(it.shown, it.real)) } }
            assertTrue("$hz Hz $speed°/s: $off", off < 5f)
        }
    }

    @Test fun crossesNorthTheShortWay() {
        val f = HeadingFilter()
        assertNull(f.value)
        assertEquals(359f, f.update(359f, 1_000_000_000), 0f)                              // the first reading as it is
        for (i in 1..20) {
            val v = f.update(if (i < 3) 359f else 1f, 1_000_000_000 + i * 20_000_000L)
            assertTrue("$v", v >= 358.9f || v <= 1.1f)
        }
        for (hz in listOf(50, 15)) for (way in listOf(1, -1))                              // a full turn each way, through 0°
            play(hz, 3.0) { way * 180 * it }.filter { it.t > 1 }.zipWithNext { a, b ->
                val step = Angles.diff(a.shown, b.shown) * way
                assertTrue("$step", step > -5f && step < 15f)
            }
        f.reset(); assertNull(f.value)
        f.update(10f, 1); assertEquals(200f, f.update(200f, 2_000_000_000), 0f)             // back after a pause: no slow swing
        assertEquals(200f, f.update(90f, 2_000_000_000), 0f)                                // the same instant twice is ignored
    }

    /** Once still, the drawing asks for no more frames. */
    @Test fun theDrawingRests() {
        val g = HeadingGlide()
        g.reading(100f, 0f, 0); assertEquals(100f, g.frame(16_000_000), 0f); assertTrue(g.settled)
        g.reading(140f, 0f, 20_000_000); g.frame(32_000_000); assertFalse(g.settled)
        for (i in 3..40) g.frame(i * 16_000_000L)
        assertTrue(g.settled); assertEquals(140f, g.frame(700_000_000), 1e-3f)
        g.reading(150f, 90f, 700_000_000); assertFalse(g.settled)                          // turning: keep drawing
    }

    /** The fallback without a rotation vector: the magnetometer's smoothing alone drags less than 4° at 180°/s. */
    @Test fun rawFieldKeepsUp() {
        for (hz in listOf(50, 15)) {
            val f = VectorFilter(0.02)
            var worst = 0f
            for (i in 0..hz * 3) {
                val a = Math.toRadians(180.0 * i / hz)
                val v = f.update(floatArrayOf(sin(a).toFloat(), cos(a).toFloat(), 0f), 1 + (i * 1e9 / hz).toLong())
                if (i > hz) worst = max(worst, abs(Angles.diff(Math.toDegrees(atan2(v[0], v[1]).toDouble()).toFloat(), 180f * i / hz)))
            }
            assertTrue("$worst", worst < 4f)
        }
    }

    // --- Flat or upright ---

    /** Screen axes to world for a phone pointing at [heading], its top raised [pitch] and leaning [roll] to the right (degrees). */
    private fun phone(heading: Double, pitch: Double, roll: Double = 0.0): FloatArray {
        val h = Math.toRadians(heading); val p = Math.toRadians(pitch); val r = Math.toRadians(roll)
        val ahead = doubleArrayOf(sin(h), cos(h), 0.0); val right = doubleArrayOf(cos(h), -sin(h), 0.0); val up = doubleArrayOf(0.0, 0.0, 1.0)
        fun mix(a: DoubleArray, x: Double, b: DoubleArray, y: Double) = DoubleArray(3) { a[it] * x + b[it] * y }
        val top = mix(ahead, cos(p), up, sin(p)); val glass = mix(up, cos(p), ahead, -sin(p))
        val x = mix(right, cos(r), glass, -sin(r)); val z = mix(glass, cos(r), right, sin(r))
        return FloatArray(9) { val row = it / 3; when (it % 3) { 0 -> x[row]; 1 -> top[row]; else -> z[row] }.toFloat() }
    }

    @Test fun headingHoldsFromFlatToUprightAndBack() {
        for (heading in listOf(0.0, 90.0, 359.0, 200.0)) {
            val axis = HeadingAxis()
            var t = 0L
            for (pitch in (0..110) + (110 downTo -110) + (-110..0)) {
                t += 20_000_000
                val got = axis.update(phone(heading, pitch.toDouble()), t)
                assertEquals("$heading at $pitch", 0f, Angles.diff(heading.toFloat(), got), 0.1f)
            }
        }
    }

    /** Leaning sideways the two axes do not agree: the change melts in instead of jumping, and it does not flap at the edge. */
    @Test fun changingAxisNeverJumps() {
        val axis = HeadingAxis()
        var t = 0L; var last: Float? = null; var worst = 0f; var changes = 0; var was = false
        for (i in 0..600) {                                                                // flat, upright, flat, upright; 20° to the side, trembling
            t += 20_000_000
            val pitch = 45 - 45 * cos(i / 60.0) + 3 * sin(i * 1.7)
            val got = axis.update(phone(80.0, pitch, 20.0), t)
            last?.let { worst = max(worst, abs(Angles.diff(it, got))) }
            last = got
            if (axis.upright != was) { changes++; was = axis.upright }
        }
        println("MOTION axis change worst step: %.1f° in 20 ms, $changes changes".format(worst))
        assertTrue("$worst", worst < 3f)
        assertEquals(3, changes)                                                           // one per raise or lowering, none extra
        val edge = HeadingAxis(); var flips = 0; var on = false
        for (i in 0..200) { edge.update(phone(10.0, 50.0 + 4.9 * min(1.0, max(-1.0, 2 * sin(i.toDouble())))), i * 20_000_000L); if (edge.upright != on) { on = edge.upright; flips++ } }
        assertTrue("$flips", flips <= 1)
    }

    /** Upright and turning on the spot, right is still right. */
    @Test fun uprightTurnsTheSameWay() {
        val axis = HeadingAxis()
        axis.update(phone(10.0, 85.0), 20_000_000); assertTrue(axis.upright)
        assertEquals(100f, axis.update(phone(100.0, 85.0), 5_000_000_000), 0.1f)
        axis.reset(); assertFalse(axis.upright)
        assertEquals(30f, axis.update(phone(30.0, 0.0, 15.0), 20_000_000), 2f)
    }
}
