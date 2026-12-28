package com.zirakusa.brujula.ui

import android.content.SharedPreferences
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.zirakusa.brujula.data.Accuracy
import com.zirakusa.brujula.data.Alignment
import com.zirakusa.brujula.data.AlignmentTracker
import com.zirakusa.brujula.data.Angles
import com.zirakusa.brujula.data.Guidance
import com.zirakusa.brujula.data.Calibration
import com.zirakusa.brujula.data.Geo
import com.zirakusa.brujula.data.LatLon
import com.zirakusa.brujula.data.Place
import com.zirakusa.brujula.data.Places
import com.zirakusa.brujula.data.Sun
import com.zirakusa.brujula.data.Fix
import com.zirakusa.brujula.data.Heading
import com.zirakusa.brujula.data.HeadingGlide
import com.zirakusa.brujula.data.Deviation
import com.zirakusa.brujula.data.TickDetector
import com.zirakusa.brujula.data.TurnCounter
import com.zirakusa.brujula.data.TurnEvent
import com.zirakusa.brujula.data.TurnPhase
import com.zirakusa.brujula.data.TurnSource
import com.zirakusa.brujula.data.Tilt
import com.zirakusa.brujula.data.TiltGlide
import com.zirakusa.brujula.ui.theme.Accent
import com.zirakusa.brujula.ui.theme.LookDefaults
import com.zirakusa.brujula.ui.theme.ThemeMode

enum class Page { COMPASS, LOCATION, CALIBRATION, SETTINGS, NODE_MAP, TURN, GEOLOGY }

/** A short vibration the activity plays (the system's haptic feedback, which follows the phone's own setting). */
enum class Feedback { TICK, LOCK, CALIBRATED, ALIGNED, NEAR, REACHED }

/** What the phone's magnetic model (no internet) says for a place: declination (east positive) and the field (µT). */
data class Magnetic(val declination: Float, val expectedMicrotesla: Float)

/**
 * The only owner of what the screens show: the heading, the sensor's accuracy, the position and the page. The activity
 * feeds it from the sensors; tests set it by hand. «Calibrar la Brújula» opens by itself when the accuracy drops to low
 * or unreliable and closes by itself when it is high again. Ajustes (Temas, Rumbos) are kept in [prefs].
 */
class CompassState(
    private val prefs: SharedPreferences,
    /** The phone's World Magnetic Model for a position (GeomagneticField); null in tests without one. */
    private val model: (Fix) -> Magnetic? = { null },
    private val clock: () -> Long = System::currentTimeMillis,
    /** The count of «Giro», shared with Arka's `compass_turn`. */
    private val turns: TurnCounter = TurnCounter(),
    /** «Alineación»; its side is shared with Arka's `compass_level`. */
    private val tracker: AlignmentTracker = AlignmentTracker(),
    /** What Arka asks for and the person has not answered. */
    kv: com.zirakusa.brujula.data.KeyValues = com.zirakusa.brujula.data.MapValues(),
) {
    /** Arka's only request: to know where the phone is for a while. */
    val asks = AskDesk(kv, clock, com.zirakusa.brujula.mcp.CompassTools::still)
    private val pass = com.zirakusa.brujula.data.LocationPass(kv, clock)
    fun answer(ask: com.zirakusa.brujula.data.Ask, yes: Boolean) = asks.decide(ask, yes) { pass.give(); true }
    /** «Ajustes» opens on «Conexión IPC con Gateway Hub» (from its notification). */
    var openHub by mutableStateOf(false)

    var heading by mutableFloatStateOf(0f); private set
    /** The heading as drawn on this frame ([frame]): it moves between readings. Read it only while drawing. */
    var drawnHeading by mutableFloatStateOf(0f); private set
    /** Counts the readings: while nothing is moving, the frame loop sleeps until it changes. */
    var readings by mutableIntStateOf(0); private set
    private val glide = HeadingGlide()
    var hasReading by mutableStateOf(false); private set
    var hasCompass by mutableStateOf(true)
    /** The phone has an accelerometer: the level works (it needs no magnetometer). */
    var hasLevel by mutableStateOf(true)
    /** «Geología» runs on this phone. */
    var hasGeology by mutableStateOf(false)
    var accuracy by mutableStateOf(Accuracy.HIGH); private set
    var fix by mutableStateOf<Fix?>(null); private set
    var locationAllowed by mutableStateOf(false)
    /** The phone's location is turned off (no position will come until it is on); the activity checks it. */
    var locationOff by mutableStateOf(false)
    var page by mutableStateOf(Page.COMPASS)
    /** Satellites used in the position and seen (GPS, no internet needed); null until the GPS answers. */
    var satellites by mutableStateOf<Pair<Int, Int>?>(null); private set
    var magnetic by mutableStateOf<Magnetic?>(null); private set
    /** North from the map (true) instead of the magnetic one, when the position is known. On by default. */
    var trueNorth by mutableStateOf(prefs.getBoolean(TRUE_NORTH, true)); private set
    var places by mutableStateOf(Places.read(prefs.getString(PLACES, null))); private set
    /** The place the compass points to («Ir»), by index in [places]. */
    var target by mutableStateOf<Int?>(prefs.getInt(TARGET, -1).takeIf { it >= 0 }); private set
    // «Calibrar»: the field now (µT) and the directions the phone has been turned through.
    var field by mutableFloatStateOf(0f); private set
    var seen by mutableStateOf(emptySet<Int>()); private set
    /** Where «Calibrar» goes back to (the compass, or Ajustes when opened from there). */
    private var calibrationBack = Page.COMPASS

    /** Where «up» points (the level); null until the sensor answers. */
    var tilt by mutableStateOf<Tilt?>(null); private set
    /** The tilt as drawn on this frame; read it only while drawing. */
    var drawnTilt by mutableStateOf<Tilt?>(null); private set
    private val tiltGlide = TiltGlide()
    /** «Alineación»: what is missing to be flat and on the locked heading, in whole degrees; null until the sensor answers. */
    var guidance by mutableStateOf<Guidance?>(null); private set
    /** The page «Alineación» is in front: only there does fitting vibrate. */
    var aligning = false
    /** The phone has a barometer; the activity sets it. */
    var hasBarometer by mutableStateOf(false)
    /** Air pressure in hPa, when the barometer has answered. */
    var pressure by mutableStateOf<Float?>(null); private set
    /** The locked heading, magnetic degrees (the deviation is the same from either north); null when free. */
    var locked by mutableStateOf(prefs.getFloat(LOCKED, -1f).takeIf { it >= 0f }); private set
    /** Ajustes › «Vibrar cada 30°»: off by default. */
    var ticks by mutableStateOf(prefs.getBoolean(TICKS, false)); private set
    /** «Calibrada»: shown for a moment after the calibration closed by itself. */
    var calibratedNotice by mutableStateOf(false); private set
    /** The activity plays these; tests listen. */
    var feedback: (Feedback) -> Unit = {}
    private val tick = TickDetector()

    // «Giro»: how much, which way, repeating and with sound (remembered), and the count itself.
    var turnGoal by mutableStateOf(prefs.getInt(TURN_GOAL, 90).takeIf { it in TurnCounter.GOALS }); private set
    var turnSide by mutableIntStateOf(if (prefs.getInt(TURN_SIDE, 1) < 0) -1 else 1); private set
    var turnRepeat by mutableStateOf(prefs.getBoolean(TURN_REPEAT, false)); private set
    /** A beep at the goal: off by default. */
    var turnSound by mutableStateOf(prefs.getBoolean(TURN_SOUND, false)); private set
    /** What this phone can measure it with; the activity sets it. */
    var turnSource by mutableStateOf(TurnSource.NONE)
    var turn by mutableStateOf(turns.state); private set
    /** What was asked at «Empezar» (it does not change with each reading). */
    var turnSetup by mutableStateOf(turns.state); private set

    val turnRunning by derivedStateOf { turn.phase == TurnPhase.RUNNING }

    fun changeTurn(goal: Int? = turnGoal, side: Int = turnSide, repeat: Boolean = turnRepeat, sound: Boolean = turnSound) {
        turnGoal = goal; turnSide = side; turnRepeat = repeat; turnSound = sound
        prefs.edit { putInt(TURN_GOAL, goal ?: 0); putInt(TURN_SIDE, side); putBoolean(TURN_REPEAT, repeat); putBoolean(TURN_SOUND, sound) }
    }
    fun startTurn() {
        if (turnSource == TurnSource.NONE) return
        turns.start(turnGoal, turnSide, turnRepeat, turnSource); turn = turns.state; turnSetup = turn
    }
    fun pauseTurn() { turns.pause(); turn = turns.state }
    fun resumeTurn() { turns.resume(); turn = turns.state }
    fun stopTurn() { turns.stop(); turn = turns.state }
    /** A direction from the turn's sensor, or from the compass's whole rotation on phones without it. */
    fun onTurn(direction: Float) {
        if (turn.phase != TurnPhase.RUNNING) return
        val event = turns.reading(direction); turn = turns.state
        when (event) { TurnEvent.NEAR -> feedback(Feedback.NEAR); TurnEvent.REACHED -> feedback(Feedback.REACHED); null -> Unit }
    }

    var themeMode by mutableStateOf(prefs.getString(THEME, null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK)
        private set
    var accent by mutableStateOf(prefs.getString(ACCENT, null)?.let { runCatching { Accent.valueOf(it) }.getOrNull() } ?: LookDefaults.accent)
        private set
    var amoled by mutableStateOf(prefs.getBoolean(AMOLED, LookDefaults.AMOLED)); private set
    /** Direction names with 8 (Noroeste) or 16 (Nornoroeste) points. */
    var points by mutableIntStateOf(prefs.getInt(POINTS, 8).takeIf { it == 16 } ?: 8); private set

    fun changeTheme(mode: ThemeMode) { themeMode = mode; prefs.edit { putString(THEME, mode.name) } }
    fun changeAccent(next: Accent) { accent = next; prefs.edit { putString(ACCENT, next.name) } }
    fun changeAmoled(on: Boolean) { amoled = on; prefs.edit { putBoolean(AMOLED, on) } }
    fun changePoints(next: Int) { points = if (next == 16) 16 else 8; prefs.edit { putInt(POINTS, points) } }

    fun onHeading(h: Heading) {
        glide.reading(h.degrees, h.rate, h.nanos)
        // The first one is shown at once; at rest nothing changes, so nothing is redrawn.
        if (!hasReading) drawnHeading = glide.frame(h.nanos)
        if (heading != h.degrees || h.rate != 0f) readings++
        heading = h.degrees; hasReading = true
        guide()
        if (ticks && page == Page.COMPASS && tick.update(shownHeading)) feedback(Feedback.TICK)
    }
    /** One frame of the drawing; false when nothing is left to move. */
    fun frame(nanos: Long): Boolean {
        drawnHeading = glide.frame(nanos); drawnTilt = tiltGlide.frame(nanos)
        return !glide.settled || !tiltGlide.settled
    }
    /** Only what the eye would notice counts as a change: a phone on the table is not redrawn. */
    fun onTilt(next: Tilt) {
        val t = next.unit
        if (tilt?.near(t) == true) return
        if (tilt == null) drawnTilt = t
        tilt = t; tiltGlide.reading(t); readings++
        guide()
    }
    private fun guide() {
        val t = tilt ?: return
        val was = guidance?.aligned == true
        val next = tracker.update(t, locked?.takeIf { hasReading }?.let { Alignment.turn(heading, it) })
        guidance = next
        if (next.aligned && !was && aligning && page == Page.COMPASS) feedback(Feedback.ALIGNED)
    }
    fun onPressure(hpa: Float) { pressure = hpa }

    /** A touch on the dial: lock the heading now, or free it if locked. Nothing to lock before the first reading. */
    fun toggleLock() {
        if (locked == null && !hasReading) return
        locked = if (locked != null) null else heading
        prefs.edit { if (locked == null) remove(LOCKED) else putFloat(LOCKED, locked!!) }
        guide()
        feedback(Feedback.LOCK)
    }
    /** The locked heading in the dial's frame (true north when used). */
    val lockedShown get() = locked?.let { if (usingTrueNorth) Geo.trueHeading(it, magnetic!!.declination) else it }
    /** How far the phone has turned from the lock; null when free. */
    val deviation get() = locked?.takeIf { hasReading }?.let { Deviation.of(it, heading) }

    fun changeTicks(on: Boolean) { ticks = on; tick.reset(); prefs.edit { putBoolean(TICKS, on) } }
    fun dismissCalibrated() { calibratedNotice = false }
    fun onFix(next: Fix) { fix = next; magnetic = model(next) }
    fun onSatellites(used: Int, total: Int) { satellites = used to total }

    /** Raw magnetometer reading: its strength, and (while «Calibrar» is open) one more direction seen. */
    fun onField(x: Float, y: Float, z: Float) {
        field = Calibration.strength(x, y, z)
        if (page == Page.CALIBRATION) Calibration.bin(x, y, z).takeIf { it >= 0 && it !in seen }?.let { seen = seen + it }
    }

    val fieldStatus get() = Calibration.field(field, magnetic?.expectedMicrotesla)
    val calibrated get() = Calibration.good(accuracy, seen, fieldStatus)

    /** True north is used when it is chosen and the declination is known (it needs the position, not internet). */
    val usingTrueNorth get() = trueNorth && magnetic != null
    /** The heading shown: from true north when [usingTrueNorth], else magnetic. */
    val shownHeading get() = framed(heading)
    /** The same for drawing, frame by frame: read it only inside a Canvas, so a turn repaints it and recomposes nothing. */
    val drawnShown get() = framed(drawnHeading)
    private fun framed(magneticDegrees: Float) = magnetic?.takeIf { trueNorth }?.let { Geo.trueHeading(magneticDegrees, it.declination) } ?: magneticDegrees

    /** A direction from true north, turned into the frame the dial uses (magnetic when the declination is unknown). */
    fun shown(trueBearing: Float) = if (usingTrueNorth) trueBearing else Angles.wrap(trueBearing - (magnetic?.declination ?: 0f))

    val targetPlace get() = target?.let { places.getOrNull(it) }
    /** Distance (m) and direction (degrees, frame of the dial) to the chosen place, when the position is known. */
    val toTarget: Pair<Double, Float>? get() {
        val from = fix?.at ?: return null; val to = targetPlace?.at ?: return null
        return Geo.distance(from, to) to shown(Geo.bearing(from, to))
    }
    /** The sun's direction (frame of the dial) while it is up: north without trusting the magnetometer. */
    val sun: Float? get() = fix?.let { f -> Sun.at(f.at, clock()).takeIf { it.up }?.let { shown(it.azimuth) } }

    fun changeTrueNorth(on: Boolean) { trueNorth = on; prefs.edit { putBoolean(TRUE_NORTH, on) } }

    /** Saves where the phone is now; false when there is no position yet. */
    fun saveHere(name: String): Boolean {
        val at = fix?.at ?: return false
        return addPlace(name, at)
    }

    fun addPlace(name: String, at: LatLon): Boolean {
        if (places.size >= Places.MAX) return false
        putPlaces(places + Place(Places.clean(name, places.size + 1), at)); return true
    }

    fun removePlace(index: Int) {
        if (index !in places.indices) return
        putPlaces(places.filterIndexed { i, _ -> i != index })
        target = target?.let { t -> when { t == index -> null; t > index -> t - 1; else -> t } }
        prefs.edit { putInt(TARGET, target ?: -1) }
    }

    /** The saved places as a map of nodes, with where the phone is («Tú») when known. */
    val nodeMap get() = com.zirakusa.brujula.data.NodeMap.of(places, fix?.at)

    /** «Ir»: the compass points to it (again: stop). */
    fun goTo(index: Int?) { target = index?.takeIf { it in places.indices && it != target }; prefs.edit { putInt(TARGET, target ?: -1) } }

    private fun putPlaces(next: List<Place>) { places = next; prefs.edit { putString(PLACES, Places.write(next)) } }

    fun onAccuracy(next: Accuracy) {
        val was = accuracy
        accuracy = next
        when {
            next.needsCalibration && !was.needsCalibration && page == Page.COMPASS -> openCalibration()
            next == Accuracy.HIGH && page == Page.CALIBRATION && fieldStatus != Calibration.Field.STRONG -> {
                closeCalibration(); calibratedNotice = true; feedback(Feedback.CALIBRATED)
            }
        }
    }

    fun openCalibration(from: Page = page) { calibrationBack = if (from == Page.SETTINGS) Page.SETTINGS else Page.COMPASS; seen = emptySet(); page = Page.CALIBRATION }
    fun closeCalibration() { page = calibrationBack }

    /** The system back button: true when it was used here (the app stays open). */
    fun back(): Boolean {
        page = when (page) {
            Page.COMPASS -> return false
            Page.CALIBRATION -> calibrationBack
            Page.LOCATION -> Page.COMPASS
            Page.GEOLOGY -> Page.COMPASS
            Page.SETTINGS -> Page.COMPASS
            Page.NODE_MAP -> Page.LOCATION
            Page.TURN -> { pauseTurn(); Page.COMPASS }
        }
        return true
    }

    companion object {
        private const val THEME = "theme"
        private const val ACCENT = "accent"
        private const val AMOLED = "amoled"
        private const val POINTS = "points"
        private const val TRUE_NORTH = "true_north"
        private const val PLACES = "places"
        private const val TARGET = "target"
        /** Read by Arka's `compass_deviation` too (McpMode). */
        const val LOCKED = "locked"
        private const val TURN_GOAL = "turn_goal"
        private const val TURN_SIDE = "turn_side"
        private const val TURN_REPEAT = "turn_repeat"
        private const val TURN_SOUND = "turn_sound"
        private const val TICKS = "ticks_30"
    }
}
