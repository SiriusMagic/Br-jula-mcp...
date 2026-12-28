package com.zirakusa.brujula

import android.content.Intent
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import com.zirakusa.brujula.data.SharedValues
import com.zirakusa.brujula.ui.AskEnd
import com.zirakusa.familia.hub.HubAsk
import com.zirakusa.familia.hub.HubIpc
import kotlinx.coroutines.launch
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import com.zirakusa.brujula.data.BodyTurn
import com.zirakusa.brujula.data.TurnPhase
import com.zirakusa.brujula.data.TurnSource
import com.zirakusa.brujula.mcp.McpMode
import com.zirakusa.brujula.sensors.Buzzer
import com.zirakusa.brujula.ui.AppActions
import com.zirakusa.brujula.ui.BrujulaApp
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.Feedback
import com.zirakusa.brujula.ui.Page
import com.zirakusa.brujula.ui.theme.BrujulaTheme
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.familia.Languages

/** Feeds [CompassState] from the compass and the position while the screen is visible; starts Modo MCP. */
class MainActivity : ComponentActivity() {
    /** Ajustes › Idioma (family module, as in Stone). */
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Languages.wrap(newBase))

    private lateinit var state: CompassState
    private val compass by lazy { BrujulaApplication.of(this).compass }
    private val location by lazy { BrujulaApplication.of(this).location }
    private val turnSensor by lazy { BrujulaApplication.of(this).turnSensor }
    private val buzzer by lazy { Buzzer(this) }
    private val barometer by lazy { BrujulaApplication.of(this).barometer }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state.locationAllowed = location.allowed()
        location.restart()
    }

    private val askAsks = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppIcon.load(this)
        enableEdgeToEdge()
        state = CompassState(getSharedPreferences("ajustes", Context.MODE_PRIVATE), model = { fix ->
            // Android's own World Magnetic Model: declination and expected field for this place, without internet.
            val g = android.hardware.GeomagneticField(fix.latitude.toFloat(), fix.longitude.toFloat(), (fix.altitude ?: 0.0).toFloat(), System.currentTimeMillis())
            com.zirakusa.brujula.ui.Magnetic(g.declination, g.fieldStrength / 1000f)
        }, turns = BrujulaApplication.of(this).turns, tracker = BrujulaApplication.of(this).alignment, kv = SharedValues(this))
        state.hasCompass = compass.available
        state.hasBarometer = barometer.available
        state.hasLevel = compass.hasAccelerometer
        state.hasGeology = compass.hasAccelerometer && com.zirakusa.brujula.geo.GeoDesk.offered
        state.turnSource = when { turnSensor.available -> TurnSource.GAME; compass.available -> TurnSource.COMPASS; else -> TurnSource.NONE }
        // After a restart of the screen nothing was counted meanwhile: say so with a pause.
        state.pauseTurn()
        if (state.turn.phase != TurnPhase.IDLE) state.page = Page.TURN
        state.feedback = ::haptic
        McpMode.load(this)
        HubIpc.load(this)
        state.asks.onDecided = { AskNotes.cancel(this, it) }
        state.asks.onEnd = { Toast.makeText(this, when (it) { AskEnd.DONE -> R.string.ask_place_done; AskEnd.CHANGED -> R.string.ask_changed; AskEnd.GONE -> R.string.ask_gone }, Toast.LENGTH_LONG).show() }
        lifecycleScope.launch { snapshotFlow { HubIpc.enabled }.collect { if (it) askNotifications() } }
        if (savedInstanceState == null) handle(intent)
        setContent {
            BrujulaTheme(state.themeMode, state.amoled, state.accent) {
                // The turn's sensor is on only while a turn is being counted.
                val counting = state.turnRunning
                LaunchedEffect(counting) {
                    turnSensor.stop(); compass.onRotation = null
                    if (counting && state.turn.source == TurnSource.GAME) turnSensor.start(state::onTurn)
                    if (counting && state.turn.source == TurnSource.COMPASS) BodyTurn().let { body -> compass.onRotation = { m, nanos -> state.onTurn(body.update(m, nanos)) } }
                    // An arm in motion must not turn the screen: that would restart it and pause the count.
                    requestedOrientation = if (counting) ActivityInfo.SCREEN_ORIENTATION_LOCKED else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
                val lightBars = CompassColors.isLight
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).run {
                        isAppearanceLightStatusBars = lightBars; isAppearanceLightNavigationBars = lightBars
                    }
                }
                BackHandler(state.page != Page.COMPASS) { state.back() }
                BrujulaApp(state, AppActions(askLocation = ::askLocation, copyText = ::copyCoordinates,
                    retryLocation = { state.locationOff = !location.enabled(); location.restart() },
                    openLocationSettings = ::openLocationSettings))
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The screen stays on while the compass is in use, like the phone's own.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        compass.displayRotation = ::rotation
        compass.onHeading = state::onHeading
        compass.onAccuracy = { runOnUiThread { state.onAccuracy(it) } }
        compass.onField = state::onField
        compass.onTilt = state::onTilt
        compass.start(this)
        barometer.onPressure = state::onPressure
        barometer.latest?.let(state::onPressure)
        barometer.start(this)
        state.locationAllowed = location.allowed()
        state.locationOff = !location.enabled()
        location.onFix = state::onFix
        location.onSatellites = state::onSatellites
        location.latest?.let(state::onFix)
        location.start(this)
    }

    override fun onStop() {
        // Out of sight nothing is measured: «Giro» waits in pause.
        state.pauseTurn(); turnSensor.stop(); compass.onRotation = null; buzzer.release()
        BrujulaApplication.of(this).alignment.forgetSide()
        compass.stop(this); location.stop(this); barometer.stop(this)
        compass.onHeading = {}; compass.onAccuracy = {}; compass.onField = { _, _, _ -> }; compass.onTilt = {}
        barometer.onPressure = {}; location.onFix = {}; location.onSatellites = { _, _ -> }
        super.onStop()
    }

    /** Asked only when the user taps «Mostrar mi ubicación»; refusing keeps the compass working. */
    private fun askLocation() =
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))

    /** The system's haptic feedback, which follows the phone's own «vibrate on touch» setting; «Giro» has its own, stronger ([Buzzer]). */
    private fun haptic(kind: Feedback) {
        if (kind == Feedback.NEAR || kind == Feedback.REACHED) { buzzer.play(kind == Feedback.REACHED, state.turnSound); return }
        val constant = when (kind) {
            Feedback.TICK -> HapticFeedbackConstants.CLOCK_TICK
            Feedback.CALIBRATED, Feedback.ALIGNED -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
            else -> HapticFeedbackConstants.VIRTUAL_KEY
        }
        window.decorView.performHapticFeedback(constant)
    }

    /** «Activar ubicación»: Android's own location settings (nothing is turned on without the person). */
    private fun openLocationSettings() {
        runCatching { startActivity(android.content.Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
    }

    private fun rotation(): Int =
        if (Build.VERSION.SDK_INT >= 30) display?.rotation ?: Surface.ROTATION_0
        else @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation

    private fun copyCoordinates(text: String) {
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Brújula", text))
        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    override fun onResume() { super.onResume(); HubIpc.refresh() }

    /**
     * Any app can open this screen with whatever it likes in its [intent]. Only two things are read, and both just show
     * something: a request of Arka's by its number, and the page of the connection. Nothing here answers, turns the
     * location on or stops a turn. An order opened again from the recent apps is an old one.
     */
    private fun handle(intent: Intent?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.getStringExtra(ASK)?.let { intent.removeExtra(ASK); state.asks.review(it); return }
        // Never away from a turn being counted.
        if (HubAsk.opens(intent)) { intent.removeExtra(HubAsk.OPEN); if (state.turn.phase == TurnPhase.IDLE) { state.openHub = true; state.page = Page.SETTINGS } }
    }

    /** Arka's question needs notifications (Android 13+): asked once, when the person turns the connection on. */
    private fun askNotifications() {
        val values = SharedValues(this)
        if (Build.VERSION.SDK_INT < 33 || AskNotes.allowed(this) || values.get(ASKED) != null) return
        values.put(ASKED, "1")
        askAsks.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    companion object {
        /** The number of a request of Arka's, from its notification. */
        const val ASK = "ask"
        private const val ASKED = "asked_notifications"
    }
}
