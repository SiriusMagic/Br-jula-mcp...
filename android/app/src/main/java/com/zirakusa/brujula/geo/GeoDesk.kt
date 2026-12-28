package com.zirakusa.brujula.geo

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.zirakusa.brujula.data.Fix
import com.zirakusa.brujula.data.Reading
import com.zirakusa.brujula.data.RockBook
import com.zirakusa.brujula.data.RockPlane
import com.zirakusa.brujula.data.Structure
import com.zirakusa.stonegeo.core.GeoException
import com.zirakusa.stonegeo.core.GeoSession
import com.zirakusa.stonegeo.core.GeoTools
import com.zirakusa.stonegeo.core.Live
import com.zirakusa.stonegeo.core.Measurement
import com.zirakusa.stonegeo.sensors.GeoSensors
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Several measurements of the same face, averaged by the engine. */
data class Mean(val plane: RockPlane, val spread: Double)
/** What stopped a measurement: the finger left too soon, or no reading came. */
enum class Problem { SHORT, NO_SENSOR }
/** How the figure-8 ended. */
enum class EightEnd { DONE, MAGNET, MISSING }

/** What «Medir» shows. */
data class MeasureUi(
    val live: Live? = null, val fix: Fix? = null, val utm: String? = null, val declination: Double? = null,
    val hasCompass: Boolean = true, val calibrated: Boolean = false, val holding: Boolean = false,
    val taken: List<Reading> = emptyList(), val mean: Mean? = null, val problem: Problem? = null, val saved: String? = null,
    val structure: Structure = Structure.BEDDING, val overturned: Boolean = false, val notes: String = "",
)

/**
 * The only owner of the engine of «Geología» (geologia.aar, written in Rust), its sensors, its corrections and the log.
 * One for the whole app and never closed: a reading may still be on its way from the sensors' thread. It listens only
 * while the page is on screen ([start], [stop]).
 */
class GeoDesk(context: Context, private val now: () -> Long = System::currentTimeMillis) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("geology", Context.MODE_PRIVATE)
    val book = RockBook(File(app.filesDir, RockBook.FOLDER))
    private val session = GeoSession()
    private val sensors = GeoSensors(app, session)
    private val measured = mutableListOf<Measurement>()
    private val main = Handler(Looper.getMainLooper())
    private var began = 0L
    private var started = false

    var ui by mutableStateOf(MeasureUi(hasCompass = sensors.hasCompass)); private set
    /** Counts the changes of the log. */
    var revision by mutableIntStateOf(0); private set
    val canCalibrate get() = sensors.canCalibrate
    var tableDone by mutableStateOf(false); private set
    /** How much of the figure-8 is done, 0..1; null when it is not being drawn. */
    var eight by mutableStateOf<Double?>(null); private set

    init {
        prefs.getString(CALIBRATION, null)?.let { c -> runCatching { session.setCalibration(c) }.onSuccess { ui = ui.copy(calibrated = true) } }
        prefs.getString(CONTACT, null)?.split(' ')?.mapNotNull { it.toDoubleOrNull() }?.takeIf { it.size == 3 }?.let { session.setContactNormal(it.toDoubleArray()); tableDone = true }
    }

    fun start() {
        if (started) return
        started = true
        // The phone was turned with nobody watching: the north carried from before is worth nothing.
        session.retakeNorth()
        sensors.start(ui.calibrated)
    }
    fun stop() {
        started = false; cancel(); endEight(save = false); sensors.stop()
    }

    fun onFix(fix: Fix?) {
        if (fix == null || fix == ui.fix) return
        val declination = session.setSite(fix.latitude, fix.longitude, fix.altitude ?: 0.0, fix.time.takeIf { it > 0 } ?: now())
        ui = ui.copy(fix = fix, declination = declination, utm = GeoTools.utm(fix.latitude, fix.longitude))
    }
    fun takeNorth() = session.retakeNorth()

    // ── A measurement ──

    fun begin() { if (!started || eight != null) return; session.begin(); began = now(); ui = ui.copy(holding = true, problem = null) }
    private fun cancel() { if (ui.holding) { session.cancel(); ui = ui.copy(holding = false) } }
    /** Called on every step of the screen; true when a measurement has just been taken. */
    fun tick(): Boolean {
        val live = session.live()
        ui = ui.copy(live = live)
        return ui.holding && (live.progress >= 1f || now() - began > WAIT_MS) && finish()
    }
    /** The finger left, or it is complete. */
    fun finish(): Boolean {
        if (!ui.holding) return false
        ui = ui.copy(holding = false)
        return try { measured += session.finish(); retaken(); ui = ui.copy(saved = null); true }
        catch (e: GeoException) { ui = ui.copy(problem = if (e.error == "too_short") Problem.SHORT else Problem.NO_SENSOR); false }
    }
    fun discard() { measured.clear(); retaken() }
    private fun retaken() {
        val mean = if (measured.size < 2) null else GeoTools.mean(measured)?.let { m -> m.getJSONObject("plane").let { Mean(RockPlane(it.getDouble("strike"), it.getDouble("dip")), m.getDouble("spread")) } }
        ui = ui.copy(taken = measured.map { Reading(it.json) }, mean = mean)
    }
    fun write(structure: Structure = ui.structure, overturned: Boolean = ui.overturned, notes: String = ui.notes) {
        ui = ui.copy(structure = structure, overturned = overturned && structure != Structure.LINEATION, notes = notes.take(MAX_NOTES))
    }
    /** All the measurements of this face, one record each, under the same station. */
    fun save() {
        if (measured.isEmpty()) return
        val station = number("P")
        val ids = measured.map { m -> keep(JSONObject().put("station", station).put("structure", ui.structure.key).put("overturned", ui.overturned)
            .put("notes", ui.notes.trim()).put("measurement", m.json), "G") }
        measured.clear(); retaken()
        ui = ui.copy(saved = if (ids.size == 1) ids[0] else "${ids.first()} … ${ids.last()}", notes = "", overturned = false)
    }

    // ── The log ──

    fun savePhoto(photo: String, texture: JSONObject, name: String, notes: String) = keep(JSONObject().put("photos", JSONArray(listOf(photo)))
        .put("texture", texture).put("lithology", name.trim()).put("notes", notes.trim()), "R")
    fun edit(id: String, structure: Structure?, overturned: Boolean, name: String, notes: String) { book.edit(id, structure, overturned, name, notes); revision++ }
    fun delete(id: String) { book.delete(id); revision++ }

    /** With its number, the time and where the phone was, if that is known since less than two minutes ago. */
    private fun keep(record: JSONObject, prefix: String): String {
        val time = now(); val id = number(prefix)
        record.put("id", id).put("unix_ms", time)
        ui.fix?.takeIf { time - it.time in -FRESH_MS..FRESH_MS }?.let { f ->
            record.put("lat", f.latitude).put("lon", f.longitude)
            f.altitude?.let { record.put("alt_m", it) }
            f.accuracyM?.let { record.put("accuracy_m", it.toDouble()) }
        }
        book.add(JSONObject(GeoTools.recordLine(record))); revision++
        return id
    }
    /** The next one; a number is never used twice, even after deleting. */
    private fun number(prefix: String): String {
        val n = prefs.getInt(prefix, 0) + 1
        prefs.edit(commit = true) { putInt(prefix, n) }
        return "$prefix-%03d".format(java.util.Locale.ROOT, n)
    }

    // ── «Preparar» ──

    fun startEight() {
        cancel(); sensors.stop(); session.calibrationReset(); eight = 0.0
        // From the sensors' thread: one that arrives after the end must not start it again.
        sensors.onCalibration = { done -> main.post { if (eight != null) eight = done } }
        sensors.start(ui.calibrated)
    }
    /** Null when it was only given up. */
    fun endEight(save: Boolean): EightEnd? {
        if (eight == null) return null
        sensors.stop(); sensors.onCalibration = null; eight = null
        val end = if (!save) null else try {
            val c = session.calibrationSolve()
            prefs.edit { putString(CALIBRATION, c) }
            ui = ui.copy(calibrated = true); EightEnd.DONE
        } catch (e: GeoException) { if (e.error == "bad_fit") EightEnd.MAGNET else EightEnd.MISSING }
        if (started) sensors.start(ui.calibrated)
        return end
    }
    fun tableStart() = sensors.tableStart()
    fun tableRead(): DoubleArray? = sensors.tableRead()
    fun saveTable(first: DoubleArray, second: DoubleArray): Boolean {
        val n = GeoTools.tableNormal(first, second) ?: return false
        session.setContactNormal(n); tableDone = true
        prefs.edit { putString(CONTACT, n.joinToString(" ")) }
        return true
    }

    companion object {
        /** The engine is built for ARM only; the first of the list is what Android installed. */
        val offered: Boolean get() = Build.SUPPORTED_ABIS.firstOrNull() in setOf("arm64-v8a", "armeabi-v7a")
        const val MAX_NOTES = 500
        private const val WAIT_MS = 4_000L
        private const val FRESH_MS = 120_000L
        private const val CALIBRATION = "calibration"
        private const val CONTACT = "contact"
    }
}
