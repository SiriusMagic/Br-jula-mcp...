package com.zirakusa.brujula.mcp

import android.content.Context
import android.hardware.GeomagneticField
import androidx.core.content.edit
import com.zirakusa.brujula.AskNotes
import com.zirakusa.brujula.data.Ask
import com.zirakusa.brujula.data.Asked
import com.zirakusa.brujula.data.LocationPass
import com.zirakusa.brujula.data.RockBook
import com.zirakusa.brujula.data.SharedValues
import com.zirakusa.brujula.BrujulaApplication
import com.zirakusa.brujula.BuildConfig
import com.zirakusa.brujula.data.Heading
import com.zirakusa.brujula.data.Places
import com.zirakusa.brujula.data.Tilt
import com.zirakusa.brujula.data.TurnSource
import com.zirakusa.brujula.data.TurnState
import com.zirakusa.brujula.sensors.BarometerSensor
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.sensors.CompassSensor
import com.zirakusa.brujula.sensors.LocationWatcher
import kotlinx.coroutines.delay
import java.io.File

/**
 * This app's tools for Arka (Gateway Hub), answered on the phone over Android IPC only (FAMILIA.md §3): no server, port,
 * relay or stored token. [HubLinkProvider] (module `familia` › hub) checks it is Arka, the switch and the signature.
 */
object McpMode {

    private var prefs: android.content.SharedPreferences? = null
    /** The handler's key, made fresh in memory each start: it never leaves the app (Arka is checked by `familia` › hub). */
    private val token = Token(Token.secret())

    fun load(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        val p = app.getSharedPreferences("mcp", Context.MODE_PRIVATE)
        prefs = p
        // The old Modo MCP kept a hub token, the relay key and the device id here: gone with it.
        p.edit { listOf("arka", "relay", "device", "redirect", "tokens", "enabled").forEach(::remove) }
        val ajustes = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        data = BrujulaApplication.of(app).let { LiveCompass(it.compass, it.location, asks = { ask -> AskNotes.propose(app, ask) }, pass = LocationPass(SharedValues(app)), places = { Places.read(ajustes.getString("places", null)) }, log = RockBook(File(app.filesDir, RockBook.FOLDER)),
            lockedHeading = { ajustes.getFloat(CompassState.LOCKED, -1f).takeIf { v -> v >= 0f } }, barometer = it.barometer, saidSide = { it.alignment.side },
            turns = { it.turns.state }, turnSource = { if (it.turnSensor.available) TurnSource.GAME else if (it.compass.available) TurnSource.COMPASS else TurnSource.NONE }) }
    }

    private var data: CompassData? = null

    /** One JSON-RPC request from Arka (through [HubLinkProvider]). Null before [load]. */
    fun local(body: String): String? {
        val d = data ?: return null
        return kotlinx.coroutines.runBlocking {
            McpHandler({ listOf(token) }, d, BuildConfig.VERSION_NAME).handle("POST", "/mcp", mapOf("Authorization" to "Bearer ${token.secret}"), emptyMap(), body).body
        }
    }

}

/**
 * The phone's real compass and position for the tools. With the screen open the shown heading is used; with it closed the
 * sensor is turned on for a moment (and off again), and the position is the last one the phone remembers.
 */
class LiveCompass(private val compass: CompassSensor, private val location: LocationWatcher,
    private val asks: (Ask) -> Asked, private val pass: LocationPass,
    private val places: () -> List<com.zirakusa.brujula.data.Place> = { emptyList() },
    private val lockedHeading: () -> Float? = { null }, private val barometer: BarometerSensor? = null,
    private val turns: () -> TurnState = { TurnState() }, private val turnSource: () -> TurnSource = { TurnSource.NONE },
    private val saidSide: () -> Int = { 0 }, private val log: RockBook? = null) : CompassData {
    override val sharesPlace get() = pass.open
    override fun ask(ask: Ask) = asks(ask)
    override fun turn() = turns()
    override val turnBy get() = turnSource()
    override fun saved() = places()
    override fun rocks() = log?.rocks().orEmpty()
    override fun locked() = lockedHeading()
    override fun saidSide() = saidSide.invoke()
    override val hasBarometer get() = barometer?.available == true
    override val hasLevel get() = compass.hasAccelerometer

    /** Fused when there is a rotation vector, else from the accelerometer alone: works without a magnetometer. */
    override suspend fun tilt(): Tilt? {
        compass.latestTilt?.takeIf { now() - compass.latestTiltAt < FRESH_MS }?.let { return it }
        if (!compass.hasAccelerometer) return null
        val user = Any()
        val since = now()
        compass.start(user)
        try {
            repeat(WAIT_STEPS) { delay(100); if (compass.latestTiltAt > since) { delay(SETTLE_MS); return compass.latestTilt } }
            return null
        } finally { compass.stop(user) }
    }

    override suspend fun pressure(): Float? {
        val b = barometer?.takeIf { it.available } ?: return null
        b.latest?.takeIf { now() - b.latestAt < FRESH_MS }?.let { return it }
        val user = Any()
        val since = now()
        b.start(user)
        try {
            repeat(WAIT_STEPS) { delay(100); if (b.latestAt > since) return b.latest }
            return null
        } finally { b.stop(user) }
    }
    override val hasCompass get() = compass.available
    override val calibrating get() = compass.accuracy.needsCalibration

    override suspend fun heading(): Heading? {
        val fresh = compass.latest?.takeIf { now() - compass.latestAt < FRESH_MS }
        return (fresh ?: wake())?.let(::withDeclination)
    }

    override fun place(): Place {
        if (!location.allowed()) return Place.NoPermission
        val fix = location.latest ?: with(location) { lastKnown()?.toFix() }
        return fix?.let { Place.At(it) } ?: Place.NoFix
    }

    private suspend fun wake(): Heading? {
        val user = Any()
        val since = now()
        compass.start(user)
        try {
            repeat(WAIT_STEPS) { delay(100); if (compass.latestAt > since) { delay(SETTLE_MS); return compass.latest } }
            return null
        } finally { compass.stop(user) }
    }

    /** True north too, from the Earth's magnetic model at the phone's position (when known). */
    private fun withDeclination(h: Heading): Heading {
        val fix = (place() as? Place.At)?.fix ?: return h
        val field = GeomagneticField(fix.latitude.toFloat(), fix.longitude.toFloat(), 0f, fix.time.takeIf { it > 0 } ?: now())
        return h.copy(declination = field.declination)
    }

    private companion object {
        const val FRESH_MS = 2_000L
        const val WAIT_STEPS = 20
        const val SETTLE_MS = 600L
    }
}
