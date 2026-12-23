package com.zirakusa.brujula

import com.zirakusa.brujula.data.Angles
import com.zirakusa.brujula.data.TurnCounter
import com.zirakusa.brujula.data.TurnEvent
import com.zirakusa.brujula.data.TurnPhase
import com.zirakusa.brujula.data.TurnSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Giro»: degrees with no limit, turns, both ways, the goal's warnings, sets and pauses. */
class TurnTest {
    private val counter = TurnCounter()
    private var body = 350.0                                                                // starts next to north on purpose
    private val felt = mutableListOf<TurnEvent>()

    /** Turns the body by [degrees] (right positive) in small steps, as the sensor would tell. */
    private fun turn(degrees: Double, step: Double = 7.0) {
        var left = degrees
        while (left != 0.0) { val s = left.coerceIn(-step, step); left -= s; body += s; read() }
    }
    private fun read() { counter.reading(Angles.wrap(body.toFloat()))?.let { felt += it } }
    private fun begin(goal: Int?, side: Int = 1, repeat: Boolean = false) { counter.start(goal, side, repeat, TurnSource.GAME); read() }
    private val state get() = counter.state

    @Test fun countsSeveralTurnsAndBack() {
        begin(null)
        assertEquals(0.0, state.degrees, 1e-6); assertNull(state.remaining)
        turn(1000.0)
        assertEquals(1000.0, state.degrees, 0.01); assertEquals(2, state.turns)
        turn(-1000.0); assertEquals(0.0, state.degrees, 0.01); assertEquals(0, state.turns)    // turning back takes it away
        turn(-725.0); assertEquals(-725.0, state.degrees, 0.01); assertEquals(2, state.turns)  // to the left, two turns
        turn(100.0, step = 100.0); assertEquals(-625.0, state.degrees, 0.01)                   // a fast turn between two readings
        assertTrue(felt.isEmpty()); assertEquals(TurnPhase.RUNNING, state.phase)
    }

    @Test fun warnsNearAndAtTheGoal() {
        begin(90)
        turn(70.0); assertTrue(felt.isEmpty()); assertEquals(20.0, state.remaining!!, 0.01)
        turn(4.0); assertEquals(listOf(TurnEvent.NEAR), felt)
        turn(4.0); turn(-3.0); assertEquals(1, felt.size)                                        // once, not at every reading
        turn(20.0); assertEquals(listOf(TurnEvent.NEAR, TurnEvent.REACHED), felt)
        assertEquals(TurnPhase.DONE, state.phase); assertEquals(1, state.sets); assertEquals(1f, state.progress, 0f); assertTrue(state.arrived)
        val at = state.degrees; turn(50.0); assertEquals(at, state.degrees, 0.0)                 // finished: it no longer counts
    }

    @Test fun theWrongWayNeverArrives() {
        begin(45, side = -1)
        turn(300.0); assertTrue(felt.isEmpty()); assertEquals(0f, state.progress, 0f); assertEquals(345.0, state.remaining!!, 0.01)
        turn(-344.0); assertEquals(listOf(TurnEvent.NEAR), felt)
        turn(-2.0); assertEquals(TurnEvent.REACHED, felt.last()); assertEquals(-46.0, state.degrees, 0.01)
    }

    @Test fun setsGoingOnTheSameWay() {
        begin(360, repeat = true)
        turn(1090.0)
        assertEquals(3, state.sets); assertEquals(3, state.turns); assertEquals(TurnPhase.RUNNING, state.phase)
        assertEquals(3, felt.count { it == TurnEvent.REACHED }); assertEquals(3, felt.count { it == TurnEvent.NEAR })
        assertEquals(350.0, state.remaining!!, 0.01); assertEquals(10f / 360, state.progress, 0.001f)
        counter.start(45, 1, true, TurnSource.GAME); felt.clear(); read()
        turn(100.0, step = 100.0); assertEquals(2, state.sets)                                   // two at once between readings
    }

    @Test fun setsComingBackToTheStart() {
        begin(90, side = -1, repeat = true)
        repeat(4) { turn(-95.0); turn(93.0) }
        assertEquals(4, state.sets); assertEquals(0, state.turns); assertEquals(4, felt.count { it == TurnEvent.NEAR })
        turn(-40.0); turn(40.0); assertEquals(4, state.sets)                                     // half way is not a set
        turn(-95.0); turn(30.0); turn(-30.0); assertEquals(5, state.sets)                        // shaking at the goal counts once
    }

    @Test fun aPauseDoesNotCount() {
        begin(180, repeat = true)
        turn(100.0); counter.pause()
        assertEquals(TurnPhase.PAUSED, state.phase); assertTrue(state.active)
        turn(250.0); assertEquals(100.0, state.degrees, 0.01); assertTrue(felt.isEmpty())
        counter.resume(); read(); assertEquals(100.0, state.degrees, 0.01)                       // from where it is now
        turn(80.0); assertEquals(180.0, state.degrees, 0.01); assertEquals(1, state.sets)
        counter.stop(); assertEquals(TurnPhase.IDLE, state.phase); assertFalse(state.active); assertEquals(0.0, state.degrees, 0.0)
        assertNull(counter.reading(5f)); counter.resume(); assertEquals(TurnPhase.IDLE, state.phase)
    }
}
