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
            for (pitch in (0..110) + (110 downTo -110) + (-110..0))
                assertEquals("$heading at $pitch", 0f, Angles.diff(heading.toFloat(), axis.update(phone(heading, pitch.toDouble()))), 0.1f)
        }
    }

    /** What this replaced: it changed axis at 55°/40° and melted the difference by time. Kept here only to compare. */
    private class TimedAxis {
        private var upright = false; private var bias = 0f; private var last = 0L
        fun update(m: FloatArray, nanos: Long): Float {
            val next = if (upright) abs(m[7]) > 0.643f else abs(m[7]) > 0.819f
            bias *= kotlin.math.exp(-(nanos - last) / 1e9 / 0.35).toFloat(); last = nanos
            if (next != upright) { bias = Angles.diff(of(m, next), Angles.wrap(of(m, upright) + bias)); upright = next }
            return Angles.wrap(of(m, upright) + bias)
        }
        private fun of(m: FloatArray, upright: Boolean): Float {
            val side = if (m[7] >= 0) -1 else 1
            return Math.toDegrees(if (upright) atan2(side * m[2], side * m[5]).toDouble() else atan2(m[1], m[4]).toDouble()).toFloat()
        }
    }

    private fun path(d: List<Float>) = d.zipWithNext { a, b -> abs(Angles.diff(a, b)) }.sum()

    /** Leaning sideways the two axes do not agree: the heading changes with the tilt, and stops when the phone does. */
    @Test fun changingAxisFollowsTheTilt() {
        for (roll in listOf(0.0, 20.0, -20.0, 40.0, -40.0)) {
            val raise = List(200) { min(56.0, it * 0.9) }                                  // 45°/s up to 56°, then nearly 3 s still
            val swing = (0..94).map { it * 0.9 } + (94 downTo 0).map { it * 0.9 } + List(50) { 0.0 }  // up to 85°, back, and still
            fun run(pitches: List<Double>, old: Boolean): List<Float> {
                val axis = HeadingAxis(); val timed = TimedAxis()
                return pitches.mapIndexed { i, p -> phone(80.0, p, roll).let { if (old) timed.update(it, (i + 1) * 20_000_000L) else axis.update(it) } }
            }
            val after = listOf(true, false).map { path(run(raise, it).drop(63)) }
            val whole = listOf(true, false).map { path(run(swing, it)) }
            val step = listOf(true, false).map { run(swing, it).zipWithNext { a, b -> abs(Angles.diff(a, b)) }.max() }
            println("MOTION axis roll %.0f°: once still old %.1f° new %.1f°; up and down old %.1f° new %.1f°; largest step in 20 ms old %.2f° new %.2f°"
                .format(roll, after[0], after[1], whole[0], whole[1], step[0], step[1]))
            assertEquals(0f, after[1], 0.01f)
            assertTrue("${whole[1]}", whole[1] <= whole[0] + 0.1f)
            assertTrue("${step[1]}", step[1] < 3.1f)
            if (roll == 0.0) assertEquals(0f, whole[1], 0.1f)
        }
    }

    /** How much the heading moves in 3 s (after 1 s) at a fixed pose with [tremble] degrees either way on pitch and roll. */
    private fun wander(pitch: Double, roll: Double, tremble: Double, random: Random): Float {
        val axis = HeadingAxis(); val filter = HeadingFilter()
        fun shake() = (random.nextDouble() * 2 - 1) * tremble
        val seen = (1..200).map { filter.update(axis.update(phone(80.0, pitch + shake(), roll + shake())), it * 20_000_000L) }.drop(50)
        return seen.maxOf { Angles.diff(seen[0], it) } - seen.minOf { Angles.diff(seen[0], it) }
    }

    /** At any fixed pose, even from below (where both axes are opposite), a still phone gives a still heading. */
    @Test fun aStillPhoneGivesAStillHeading() {
        val random = Random(3)
        val pitches = (-85..85 step 5).flatMap { listOf(it.toDouble(), it + 2.5) }
        for (roll in -180..180 step 10) for (pitch in pitches) assertEquals("$pitch/$roll", 0f, wander(pitch, roll.toDouble(), 0.0, random), 0.01f)
        // Trembling: normal ways of holding it (leaning up to 40°), on its side, and seen from below.
        val by = listOf(0..40, 50..90, 100..180).map { rolls -> rolls.step(10).flatMap { listOf(it, -it) }.maxOf { roll -> pitches.maxOf { wander(it, roll.toDouble(), 0.5, random) } } }
        println("MOTION fixed pose trembling ±0.5°: at most %.1f° leaning up to 40°, %.1f° up to 90°, %.1f° from below".format(by[0], by[1], by[2]))
        assertTrue("$by", by[0] < 2f)
        // Where the two are opposite, the body turning is still followed.
        val below = HeadingAxis(); val first = below.update(phone(80.0, 47.5, 179.0))
        assertEquals(30f, Angles.diff(first, below.update(phone(110.0, 47.5, 179.0))), 0.5f)
    }

    /** Upright and turning on the spot, right is still right. */
    @Test fun uprightTurnsTheSameWay() {
        val axis = HeadingAxis()
        assertEquals(10f, axis.update(phone(10.0, 85.0)), 0.1f)
        assertEquals(100f, axis.update(phone(100.0, 85.0)), 0.1f)
        axis.reset()
        assertEquals(30f, axis.update(phone(30.0, 0.0, 15.0)), 2f)
    }
}
