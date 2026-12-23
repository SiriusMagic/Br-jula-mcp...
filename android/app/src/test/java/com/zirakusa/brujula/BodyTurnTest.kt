package com.zirakusa.brujula

import com.zirakusa.brujula.data.BodyTurn
import com.zirakusa.brujula.data.TurnCounter
import com.zirakusa.brujula.data.TurnSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** «Giro» counts only what the body turns about the vertical, however the phone is held or swung. 50 readings a second. */
class BodyTurnTest {
    /** Phone axes to world, by rows: leaned [roll] about its long side, then raised [pitch], then turned to [heading] (clockwise). */
    private fun phone(heading: Double, pitch: Double, roll: Double): FloatArray {
        val h = Math.toRadians(heading); val p = Math.toRadians(pitch); val r = Math.toRadians(roll)
        fun turned(x: Double, y: Double, z: Double) = doubleArrayOf(x * cos(h) + y * sin(h), y * cos(h) - x * sin(h), z)
        val x = turned(cos(r), sin(r) * sin(p), -sin(r) * cos(p)); val y = turned(0.0, cos(p), sin(p)); val z = turned(sin(r), -cos(r) * sin(p), cos(r) * cos(p))
        return FloatArray(9) { val row = it / 3; when (it % 3) { 0 -> x[row]; 1 -> y[row]; else -> z[row] }.toFloat() }
    }

    /** Pitch and roll at «Empezar»: flat, upright, and both leaning 30° to each side. */
    private val starts = listOf(0.0 to 0.0, 85.0 to 0.0, 0.0 to 30.0, 0.0 to -30.0, 85.0 to 30.0, 85.0 to -30.0)

    /** Feeds sensor → [BodyTurn] → [TurnCounter] and gives the degrees counted after each reading. */
    private fun count(readings: List<FloatArray>): List<Double> {
        val body = BodyTurn(); val counter = TurnCounter()
        counter.start(null, 1, false, TurnSource.GAME)
        return readings.mapIndexed { i, m -> counter.reading(body.update(m, (i + 1) * 20_000_000L)); counter.state.degrees }
    }

    @Test fun tiltingIsNotTurning() {
        for ((pitch, roll) in starts) for (heading in listOf(0.0, 137.0)) {
            val way = listOf(pitch, 30.0, 70.0, 30.0, 70.0, 30.0)
            val pitches = way.zipWithNext { a, b -> List(50) { a + (b - a) * it / 50 } }.flatten() + List(50) { 30.0 }
            val counted = count(pitches.map { phone(heading, it, roll) })
            println("GIRO tilt 30-70° from pitch %.0f° roll %.0f°: at most %.3f°, end %.3f°".format(pitch, roll, counted.maxOf(::abs), counted.last()))
            assertTrue("${counted.maxOf(::abs)}", counted.all { abs(it) < 1 })
        }
        // Leaned to one side and the other lying flat, and held to the ear: no turn either.
        assertTrue(count((0..200).map { phone(20.0, 0.0, 60 * sin(it / 20.0)) }).all { abs(it) < 1 })
    }

    @Test fun bodyTurnsCountExactly() {
        for ((pitch, roll) in starts) for (turn in listOf(90, 180, 360, 720).flatMap { listOf(it, -it) }) {
            val seconds = abs(turn) / 180.0
            val n = (seconds * 50).toInt()
            val counted = count((0..n + 50).map { i ->
                val done = (i / n.toDouble()).coerceAtMost(1.0)
                phone(300 + turn * done, pitch + 40 * sin(2 * PI * 1.5 * i / 50), roll)
            })
            assertEquals("from $pitch/$roll", turn.toDouble(), counted.last(), 2.0)
            if (abs(turn) == 720) println("GIRO turn $turn° swinging ±40° from pitch %.0f° roll %.0f°: %.2f°".format(pitch, roll, counted.last()))
        }
    }

    /**
     * Running on the spot: 60 s of arm at 2.5 swings a second, trembling ±1° on every axis. Leaning an upright phone does turn
     * it about the vertical, so that part comes and goes with each swing; what must not happen is that it adds up.
     */
    @Test fun armSwingDoesNotDrift() {
        val random = Random(5)
        fun shake() = random.nextDouble() * 2 - 1
        for ((pitch, roll) in starts) for (lean in listOf(0.0, 15.0)) {
            val counted = count((0..3000).map { i ->
                val a = 2 * PI * 2.5 * i / 50
                phone(50 + shake(), pitch + 40 * sin(a) + shake(), roll + lean * cos(a) + shake())
            })
            val drift = counted.takeLast(20).average() - counted.take(20).average()
            println("GIRO 60 s of swing ±40° (leaning ±%.0f°) from pitch %.0f° roll %.0f°: drift %.2f°, at most %.1f° on the way"
                .format(lean, pitch, roll, drift, counted.maxOf(::abs)))
            assertTrue("$drift", abs(drift) < 3)
        }
    }

    /** Close to turned over it cannot be told: it waits, and afterwards the count is right again. */
    @Test fun turnedOverItWaits() {
        val over = count((0..360).map { phone(10.0, it.toDouble(), 0.0) })                 // a whole somersault
        assertTrue("${over.maxOf(::abs)}", over.all { abs(it) < 1 })
        val stay = count((0..180).map { phone(10.0, it.toDouble(), 0.0) } + (0..200).map { phone(10.0 + 90 * it / 200, 180.0, 0.0) } +
            (180 downTo 0).map { phone(100.0, it.toDouble(), 0.0) })
        assertEquals(90.0, stay.last(), 2.0)
    }

    /** Paused, turned and taken up in another pose: only what is turned afterwards is added. */
    @Test fun resumingBeginsAgain() {
        val body = BodyTurn(); val counter = TurnCounter(); var t = 0L
        fun play(from: Double, to: Double, pitch: Double, roll: Double) = (0..130).forEach { t += 20_000_000; counter.reading(body.update(phone(from + (to - from) * minOf(it, 100) / 100, pitch, roll), t)) }
        counter.start(360, 1, false, TurnSource.GAME); play(0.0, 90.0, 0.0, 0.0)
        counter.pause(); counter.resume(); body.reset(); play(250.0, 300.0, 80.0, 30.0)
        assertEquals(140.0, counter.state.degrees, 1.0)
        body.reset(); assertEquals(0f, body.update(phone(77.0, 40.0, 10.0), t + 1), 0f)
    }
}
