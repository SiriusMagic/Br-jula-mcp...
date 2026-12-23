package com.zirakusa.brujula.data

import kotlin.math.abs
import kotlin.math.min

/** What measures the turn: the rotation sensor without magnetometer, or (when the phone has none) the compass heading. */
enum class TurnSource(val key: String) { GAME("game_rotation_vector"), COMPASS("compass"), NONE("none") }

enum class TurnPhase(val key: String) { IDLE("idle"), RUNNING("running"), PAUSED("paused"), DONE("done") }

/** What just happened: close to the goal, or there. */
enum class TurnEvent { NEAR, REACHED }

/**
 * «Giro» as it is now. [degrees] turned since «Empezar», with no limit: right positive, left negative. [goal] in degrees
 * (null: free) towards [side] (1 right, -1 left); [sets] times it was reached.
 */
data class TurnState(
    val phase: TurnPhase = TurnPhase.IDLE, val degrees: Double = 0.0, val goal: Int? = null, val side: Int = 1,
    val repeat: Boolean = false, val sets: Int = 0, val source: TurnSource = TurnSource.NONE,
    /** Still to go in this set; null when free or when it is done. */
    val remaining: Double? = null,
    /** How much of this set is done, 0 to 1. */
    val progress: Float = 0f,
    /** Just at the goal (it stays so until moving on). */
    val arrived: Boolean = false,
) {
    /** Whole turns completed, either way. */
    val turns get() = (abs(degrees) / 360).toInt()
    val active get() = phase == TurnPhase.RUNNING || phase == TurnPhase.PAUSED
}

/**
 * Counts how far the body has turned. Each reading adds the short way from the one before, so it goes past 360° and back
 * without losing count. What is turned during a pause does not count. When repeating, a set ends at the goal and the next
 * one begins by itself: either going on the same way (each [TurnState.goal] more is another set) or after coming back to
 * the start.
 */
class TurnCounter {
    @Volatile var state = TurnState(); private set
    private var last: Float? = null
    /** Where this set began, in degrees towards the goal's side. */
    private var zero = 0.0
    /** The goal was reached; waiting to go on or to come back. */
    private var waiting = false
    private var nearSaid = false

    fun start(goal: Int?, side: Int, repeat: Boolean, source: TurnSource) {
        last = null; zero = 0.0; waiting = false; nearSaid = false
        state = TurnState(TurnPhase.RUNNING, 0.0, goal, if (side < 0) -1 else 1, repeat && goal != null, 0, source, goal?.toDouble())
    }

    fun pause() { if (state.phase == TurnPhase.RUNNING) state = state.copy(phase = TurnPhase.PAUSED) }
    fun resume() { if (state.phase == TurnPhase.PAUSED) { last = null; state = state.copy(phase = TurnPhase.RUNNING) } }
    fun stop() { state = TurnState() }

    /** A new direction from the sensor (0–360, clockwise); only differences matter. */
    fun reading(direction: Float): TurnEvent? {
        if (state.phase != TurnPhase.RUNNING) return null
        val before = last; last = direction
        val total = state.degrees + (before?.let { Angles.diff(it, direction).toDouble() } ?: 0.0)
        val goal = state.goal?.toDouble() ?: run { state = state.copy(degrees = total); return null }
        var event: TurnEvent? = null
        var sets = state.sets
        val at = total * state.side
        if (waiting && at - zero <= min(20.0, maxOf(10.0, goal * 0.15))) { waiting = false; nearSaid = false }   // back at the start
        // Going on the same way (a fast turn between two readings may complete more than one).
        while (at - zero >= if (waiting) 2 * goal else goal) {
            if (waiting) zero += goal
            waiting = true; nearSaid = false; sets++; event = TurnEvent.REACHED
            if (!state.repeat) break
        }
        val done = at - zero
        val ahead = waiting && done >= goal                                                  // already into the next one
        val left = if (ahead) 2 * goal - done else goal - done
        val near = min(20.0, goal * 0.2)
        if (event == null && !(waiting && !ahead)) {
            if (left <= near && !nearSaid) { nearSaid = true; event = TurnEvent.NEAR }
            else if (left > near * 2) nearSaid = false                                       // turned back: it will say it again
        }
        val over = !state.repeat && waiting
        state = state.copy(phase = if (over) TurnPhase.DONE else TurnPhase.RUNNING, degrees = total, sets = sets, remaining = left.takeIf { !over },
            progress = if (over) 1f else ((if (ahead) done - goal else done) / goal).coerceIn(0.0, 1.0).toFloat(),
            arrived = waiting && abs(done - goal) <= near)
        return event
    }

    companion object { val GOALS = listOf(45, 90, 180, 360, null) }
}
