package com.zirakusa.brujula.data

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** The side of the phone to raise so it lies flat (it is the one that is lower now). */
enum class Edge(val key: String) { LEFT("left"), RIGHT("right"), TOP("top"), BOTTOM("bottom") }

/**
 * What is missing for the phone to fit the outline of «Alineación», in whole degrees (so it only changes when what is
 * read changes). [turn] is signed, positive to the right, the short way and never more than 180; null when no heading is locked.
 */
data class Guidance(val aligned: Boolean, val turn: Int?, val edge: Edge?, val raise: Int, val layFlat: Boolean) {
    val needsTurn get() = !aligned && turn != null && abs(turn) > Alignment.TURN
    val needsTilt get() = !aligned && (edge != null || layFlat)
}

/** The rules of «Alineación»: how far to turn and which edge to raise. */
object Alignment {
    /** Degrees within which it is on the locked heading and flat (same as the level's), and how far off it stays so. */
    const val TURN = 2f
    const val TURN_OUT = 4f
    const val FLAT = Tilt.LEVEL
    const val FLAT_OUT = 3f
    /** Beyond this many degrees of turn the side no longer changes by itself. */
    const val KEEP = 170f
    /** Tilted more than this, one edge no longer says it: lay it flat, face up. */
    const val HELD = 45f

    /** Signed degrees from where the phone points to the locked heading: positive, to the right; always the short way. */
    fun turn(heading: Float, locked: Float) = Angles.diff(heading, locked)

    /**
     * The same turn, but near half a turn (where both ways are as long) kept on the [side] already said: at most 180° that
     * way. The words, the arrow and `compass_level` all use this one.
     */
    fun sided(turn: Float, side: Int) = if (abs(turn) > KEEP && turn * side < 0) 180f * side else turn

    /** The lower edge and how many degrees to raise it, along the axis that is further off. */
    fun lowEdge(t: Tilt): Pair<Edge, Float> =
        if (abs(t.x) >= abs(t.y)) (if (t.x > 0) Edge.LEFT else Edge.RIGHT) to abs(t.roll)
        else (if (t.y > 0) Edge.BOTTOM else Edge.TOP) to abs(t.pitch)

    fun fits(t: Tilt, turn: Float?, flat: Float = FLAT, turned: Float = TURN) = t.fromFlat <= flat && (turn == null || abs(turn) <= turned)
}

/**
 * Follows the phone and says when it fits. It fits within [Alignment.FLAT] and [Alignment.TURN] degrees and only stops
 * beyond [Alignment.FLAT_OUT] or [Alignment.TURN_OUT], so a shaking hand does not make it flicker; near half a turn it
 * keeps to the side it had already said, and near a corner to the same edge.
 */
class AlignmentTracker {
    private var aligned = false
    /** The side last said: 1 right, -1 left, 0 none. Read by Arka's tools from another thread. */
    @Volatile var side = 0; private set
    private var edge: Edge? = null

    fun update(t: Tilt, turn: Float?): Guidance {
        aligned = if (aligned) Alignment.fits(t, turn, Alignment.FLAT_OUT, Alignment.TURN_OUT) else Alignment.fits(t, turn)
        val way = turn?.let { Alignment.sided(it, side) }
        side = way?.sign?.toInt() ?: 0
        val held = t.fromFlat > Alignment.HELD
        val (low, by) = Alignment.lowEdge(t)
        val kept = edge?.let { it to off(t, it) }?.takeIf { it.second > by - 1f } ?: (low to by)
        edge = kept.first.takeIf { !held && t.fromFlat > Alignment.FLAT }
        return Guidance(aligned, way?.roundToInt(), edge, if (edge == null) 0 else kept.second.roundToInt().coerceAtLeast(1), held)
    }

    /** Out of sight nothing is being said: the next turn is the shorter one again. */
    fun forgetSide() { side = 0 }

    /** How many degrees lower than level an edge is (negative when it is the higher one). */
    private fun off(t: Tilt, e: Edge) = when (e) { Edge.LEFT -> t.roll; Edge.RIGHT -> -t.roll; Edge.BOTTOM -> t.pitch; Edge.TOP -> -t.pitch }
}
