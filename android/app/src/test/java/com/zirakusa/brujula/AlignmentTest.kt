package com.zirakusa.brujula

import com.zirakusa.brujula.data.Alignment
import com.zirakusa.brujula.data.AlignmentTracker
import com.zirakusa.brujula.data.Edge
import com.zirakusa.brujula.data.Eye
import com.zirakusa.brujula.data.Pose
import com.zirakusa.brujula.data.Scene
import com.zirakusa.brujula.data.Tilt
import com.zirakusa.brujula.data.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** «Alineación»: the drawn object leans like the phone, the ring turns the right way, and the words match both. */
class AlignmentTest {
    private val eye = Eye()
    private val right = Vec3(1.0, 0.0, 0.0); private val top = Vec3(0.0, 1.0, 0.0); private val glass = Vec3(0.0, 0.0, 1.0)

    /** What the accelerometer says with the right edge raised [roll] degrees and the top edge raised [pitch]. */
    private fun held(roll: Double = 0.0, pitch: Double = 0.0): Tilt {
        val r = Math.toRadians(roll); val p = Math.toRadians(pitch)
        return Tilt((sin(r) * cos(p)).toFloat(), sin(p).toFloat(), (cos(r) * cos(p)).toFloat())
    }
    /** How high on the screen (up positive) a point of the object is drawn, holding the phone like [t]. */
    private fun drawnHeight(t: Tilt, point: Vec3) = -eye.see(Pose.of(t).turn(point)).y

    @Test fun flatIsFlat() {
        val p = Pose.of(Tilt(0f, 0f, 9.81f))
        listOf(right, top, glass).forEach { v -> assertEquals(0.0, (p.turn(v) - v).length, 1e-9) }
    }

    @Test fun theObjectLeansLikeThePhone() {
        val still = held()
        // Left edge down (right edge up): the object's left side goes down and its right side up, in the scene and on the screen.
        val leftDown = held(roll = 15.0)
        assertTrue(Pose.of(leftDown).turn(right * -1.0).z < -0.2); assertTrue(Pose.of(leftDown).turn(right).z > 0.2)
        assertTrue(drawnHeight(leftDown, right * -1.0) < drawnHeight(still, right * -1.0))
        assertTrue(drawnHeight(leftDown, right) > drawnHeight(still, right))
        // Right edge down.
        val rightDown = held(roll = -15.0)
        assertTrue(drawnHeight(rightDown, right) < drawnHeight(still, right)); assertTrue(Pose.of(rightDown).turn(right).z < -0.2)
        // Top edge down: the far end sinks. Top edge up: it rises and the bottom end sinks.
        val topDown = held(pitch = -15.0); val topUp = held(pitch = 15.0)
        assertTrue(Pose.of(topDown).turn(top).z < -0.2); assertTrue(drawnHeight(topDown, top) < drawnHeight(still, top))
        assertTrue(Pose.of(topUp).turn(top).z > 0.2); assertTrue(drawnHeight(topUp, top) > drawnHeight(still, top))
        assertTrue(drawnHeight(topUp, top * -1.0) < drawnHeight(still, top * -1.0))
        // By exactly as many degrees.
        assertEquals(15.0, Math.toDegrees(kotlin.math.asin(Pose.of(leftDown).turn(right).z)), 1e-4)
        assertEquals(15.0, Math.toDegrees(kotlin.math.asin(Pose.of(topUp).turn(top).z)), 1e-4)
    }

    /** It stays a rigid body in every position, and «up» in the phone is up in the scene. */
    @Test fun aPoseIsARealRotation() {
        for (t in listOf(held(30.0, 20.0), held(-80.0, 5.0), held(0.0, 90.0), Tilt(0.5f, -0.5f, -0.7f), Tilt(0f, 0f, -1f), Tilt(0f, 0f, 0f))) {
            val p = Pose.of(t); val a = p.turn(right); val b = p.turn(top); val c = p.turn(glass)
            listOf(a, b, c).forEach { assertEquals(1.0, it.length, 1e-6) }
            assertEquals(0.0, a dot b, 1e-6); assertEquals(0.0, ((a cross b) - c).length, 1e-6)      // no mirror
            if (t != Tilt(0f, 0f, 0f)) assertEquals(1.0, p.turn(Vec3(t.x.toDouble(), t.y.toDouble(), t.z.toDouble()).unit()).z, 1e-6)
        }
        val standing = Pose.of(held(pitch = 90.0))
        assertEquals(1.0, standing.turn(top).z, 1e-6); assertEquals(-1.0, standing.turn(glass).y, 1e-6)  // the screen looks at the eye
    }

    @Test fun theRingTurnsAgainstThePhone() {
        fun seen(bearing: Float, heading: Float) = eye.see(Scene.onRing(bearing, heading))
        val ahead = seen(0f, 0f)
        assertEquals(0.0, ahead.x, 1e-9); assertTrue(ahead.y < 0)                               // facing north: N at the far side
        assertTrue(seen(90f, 0f).x > 0.9); assertTrue(seen(270f, 0f).x < -0.9); assertTrue(seen(180f, 0f).y > 0)
        assertTrue(seen(0f, 30f).x < -0.3)                                                      // turning right, N slides to the left
        assertTrue(seen(0f, 330f).x > 0.3)                                                      // turning left, to the right
        assertEquals(seen(10f, 350f).x, seen(20f, 0f).x, 1e-6)                                  // across north
        // Nearer looks bigger: the south side of the ring is closer to the eye.
        assertTrue(seen(180f, 0f).scale > 1.0 && seen(0f, 0f).scale < 1.0)
        assertTrue(eye.faces(Vec3(0.0, 0.0, 0.0), glass)); assertFalse(eye.faces(Vec3(0.0, 0.0, 0.0), glass * -1.0))
        // The rim's normals point outwards.
        Scene.rim { it }.forEach { s -> val m = s.corners.reduce(Vec3::plus) * 0.25; assertTrue((s.normal dot m) > 0) }
    }

    @Test fun turnsTheShortWay() {
        assertEquals(23f, Alignment.turn(0f, 23f), 1e-4f)                                       // the goal is to the right: turn right
        assertEquals(-23f, Alignment.turn(23f, 0f), 1e-4f)
        assertEquals(20f, Alignment.turn(350f, 10f), 1e-4f); assertEquals(-20f, Alignment.turn(10f, 350f), 1e-4f)
        assertEquals(-170f, Alignment.turn(0f, 190f), 1e-4f)
        // The outline is drawn on the side the words say: goal to the right, outline turned clockwise.
        assertTrue(Scene.outline().first().let { (it.turned(20.0) - it).x > 0 })
        assertTrue(Scene.around(30.0).x > 0)
    }

    @Test fun saysWhichEdgeToRaise() {
        assertEquals(Edge.LEFT, Alignment.lowEdge(held(roll = 4.0)).first)                       // right is up: raise the left
        assertEquals(4f, Alignment.lowEdge(held(roll = 4.0)).second, 1e-3f)
        assertEquals(Edge.RIGHT, Alignment.lowEdge(held(roll = -4.0)).first)
        assertEquals(Edge.BOTTOM, Alignment.lowEdge(held(pitch = 6.0)).first)
        assertEquals(Edge.TOP, Alignment.lowEdge(held(pitch = -6.0)).first)
        // Always the edge drawn lowest.
        for (t in listOf(held(roll = 9.0, pitch = 3.0), held(-9.0, 3.0), held(3.0, 9.0), held(3.0, -9.0))) {
            val low = mapOf(Edge.LEFT to right * -1.0, Edge.RIGHT to right, Edge.TOP to top, Edge.BOTTOM to top * -1.0).minBy { Pose.of(t).turn(it.value).z }
            assertEquals(low.key, Alignment.lowEdge(t).first)
        }
    }

    @Test fun fitsWithRoomToShake() {
        val a = AlignmentTracker()
        val far = a.update(held(roll = 4.0), 23f)
        assertFalse(far.aligned); assertEquals(23, far.turn); assertEquals(Edge.LEFT, far.edge); assertEquals(4, far.raise)
        assertTrue(far.needsTurn && far.needsTilt)
        assertFalse(a.update(held(roll = 2.0), 0f).aligned); assertFalse(a.update(held(), 3f).aligned)
        assertTrue(a.update(held(roll = 1.0), 1.5f).aligned)
        assertTrue(a.update(held(roll = 2.5), 3.5f).aligned)                                     // shaking: still in
        val out = a.update(held(roll = 2.5), 4.5f)
        assertFalse(out.aligned)
        assertFalse(a.update(held(roll = 2.5), 3.5f).aligned)                                    // and not back until it really fits
        assertTrue(a.update(held(), -2f).aligned)
        assertFalse(a.update(held(pitch = 3.5), 0f).aligned)
        // Nothing locked: only flat is asked.
        val b = AlignmentTracker()
        assertTrue(b.update(held(), null).aligned); assertNull(b.update(held(roll = 9.0), null).turn)
    }

    @Test fun doesNotChangeItsMindAtTheLimits() {
        val a = AlignmentTracker()
        assertEquals(178, a.update(held(), 178f).turn)
        for (past in listOf(-179f, -171f)) assertEquals(180, a.update(held(), past).turn)         // past half a turn: still to the right, never more
        assertEquals(1, a.side)
        assertEquals(-160, a.update(held(), -160f).turn); assertEquals(-1, a.side)
        assertEquals(-180, a.update(held(), 175f).turn)                                          // the same the other way
        a.forgetSide(); assertEquals(175, a.update(held(), 175f).turn)
        for (d in -180..180) for (side in -1..1) assertTrue(kotlin.math.abs(Alignment.sided(d.toFloat(), side)) <= 180f)
        val b = AlignmentTracker()
        assertEquals(Edge.LEFT, b.update(held(roll = 10.0, pitch = 9.8), null).edge)
        assertEquals(Edge.LEFT, b.update(held(roll = 9.8, pitch = 10.2), null).edge)
        assertEquals(Edge.BOTTOM, b.update(held(roll = 8.0, pitch = 10.2), null).edge)
        val up = b.update(held(pitch = 85.0), null)
        assertTrue(up.layFlat && up.needsTilt); assertNull(up.edge)
        assertTrue(b.update(Tilt(0f, 0f, -1f), null).layFlat)                                    // face down is not flat
    }
}
