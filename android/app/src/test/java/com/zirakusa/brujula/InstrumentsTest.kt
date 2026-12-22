package com.zirakusa.brujula

import com.zirakusa.brujula.data.Barometer
import com.zirakusa.brujula.data.Deviation
import com.zirakusa.brujula.data.Dms
import com.zirakusa.brujula.data.ScreenShape
import com.zirakusa.brujula.data.TickDetector
import com.zirakusa.brujula.data.Tilt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** Locked heading and deviation, the level, the barometric altitude, the 30° tick and the wide layout: pure maths. */
class InstrumentsTest {
    @Test fun deviationCrossesNorthTheShortWay() {
        assertEquals(20f, Deviation.of(350f, 10f).degrees, 1e-4f)
        assertEquals(-20f, Deviation.of(10f, 350f).degrees, 1e-4f)
        assertEquals(15f, Deviation.of(100f, 115f).degrees, 1e-4f)
        assertEquals(Deviation.Side.RIGHT, Deviation.of(100f, 115f).side)
        assertEquals(Deviation.Side.LEFT, Deviation.of(0f, 345f).side)
        assertEquals(15, Deviation.of(0f, 345f).whole)
        assertEquals(Deviation.Side.ON_COURSE, Deviation.of(359f, 0.5f).side)
        assertEquals(180, Deviation.of(0f, 180f).whole)
        assertEquals(0f, Deviation.of(42f, 42f).degrees, 0f)
        assertEquals(Deviation.Side.ON_COURSE, Deviation.of(42f, 42f).side)
    }

    @Test fun levelFlatTiltedAndUpright() {
        val flat = Tilt(0f, 0f, 9.81f)
        assertTrue(flat.level); assertFalse(flat.upright)
        assertEquals(0f, flat.fromFlat, 1e-3f)
        assertEquals(0f to 0f, flat.bubble)

        // Right edge raised 10°: roll +10, the bubble floats right (to the high side).
        val a = Math.toRadians(10.0)
        val right = Tilt(sin(a).toFloat(), 0f, cos(a).toFloat())
        assertEquals(10f, right.roll, 1e-3f); assertEquals(10f, right.fromFlat, 1e-3f)
        assertFalse(right.level)
        assertEquals(0.5f, right.bubble.first, 1e-3f); assertEquals(0f, right.bubble.second, 1e-3f)

        // Top edge raised: the bubble goes up the screen (negative y as drawn).
        val top = Tilt(0f, sin(a).toFloat(), cos(a).toFloat())
        assertEquals(10f, top.pitch, 1e-3f); assertEquals(-0.5f, top.bubble.second, 1e-3f)

        // Far over: the bubble stays on the rim.
        val far = Tilt(1f, 1f, 0.2f)
        val (bx, by) = far.bubble
        assertEquals(1f, bx * bx + by * by, 1e-3f)

        // Standing on its bottom edge, leaning 1°: upright, level within 1.5°.
        val lean = Math.toRadians(1.0)
        val upright = Tilt(sin(lean).toFloat(), cos(lean).toFloat(), 0f)
        assertTrue(upright.upright); assertEquals(1f, upright.edge, 1e-3f); assertTrue(upright.level)
        // On its long side (landscape), leaning the other way 5°.
        val side = Math.toRadians(5.0)
        val landscape = Tilt(cos(side).toFloat(), -sin(side).toFloat(), 0f)
        assertEquals(5f, landscape.edge, 1e-3f); assertFalse(landscape.level)
        assertEquals(0.25f, landscape.bar, 1e-3f)
        assertEquals(-1f, Tilt(-0.7f, 0.7f, 0f).bar, 1e-3f)   // 45° over: the bubble stays at the end
    }

    /** The accelerometer's axes turned to the screen's for each rotation (quarter turns). */
    @Test fun tiltFromTheAccelerometerFollowsTheScreen() {
        assertEquals(Tilt(1f, 2f, 9f), Tilt.fromDevice(1f, 2f, 9f, 0))
        assertEquals(Tilt(2f, -1f, 9f), Tilt.fromDevice(1f, 2f, 9f, 1))
        assertEquals(Tilt(-1f, -2f, 9f), Tilt.fromDevice(1f, 2f, 9f, 2))
        assertEquals(Tilt(-2f, 1f, 9f), Tilt.fromDevice(1f, 2f, 9f, 3))
        assertTrue(Tilt.fromDevice(0f, 0f, 9.81f, 1).level)
    }

    @Test fun barometricAltitude() {
        assertEquals(0f, Barometer.altitude(1013.25f), 0.01f)
        assertEquals(110.9f, Barometer.altitude(1000f), 0.5f)
        assertEquals(988.5f, Barometer.altitude(900f), 1f)
        assertEquals(2498.5f, Barometer.altitude(747f), 0.5f)
        assertEquals(0f, Barometer.altitude(1020f, seaLevel = 1020f), 0.01f)
        assertTrue(Barometer.altitude(1030f) < 0f)
        assertTrue(Barometer.valid(1013f)); assertFalse(Barometer.valid(0f)); assertFalse(Barometer.valid(2000f))
    }

    @Test fun tickEvery30DegreesOnce() {
        val t = TickDetector()
        assertFalse(t.update(25f))
        assertTrue(t.update(29.5f))        // entering 30°
        assertFalse(t.update(30.8f))       // still there
        assertFalse(t.update(29.2f))       // shaking on the edge: no second tick
        assertFalse(t.update(31.9f))
        assertFalse(t.update(34f))         // left it
        assertTrue(t.update(30.5f))        // back: a new tick
        assertTrue(t.update(359.4f))       // north, from the other side
        assertFalse(t.update(0.6f))
        assertFalse(t.update(15f))
        t.reset()
        assertTrue(t.update(0.2f))
    }

    @Test fun dmsAndWideLayout() {
        assertEquals("3°36′23″", Dms.format(-3.606389))
        assertEquals("0°00′00″", Dms.format(0.0))
        assertEquals("1°00′00″", Dms.format(0.99999))
        assertTrue(ScreenShape.wide(411, landscape = true))
        assertFalse(ScreenShape.wide(411, landscape = false))
        assertTrue(ScreenShape.wide(600, landscape = false))
    }
}
