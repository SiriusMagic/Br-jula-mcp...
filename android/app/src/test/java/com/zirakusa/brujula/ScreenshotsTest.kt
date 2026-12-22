package com.zirakusa.brujula

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.zirakusa.brujula.data.Accuracy
import com.zirakusa.brujula.data.Fix
import com.zirakusa.brujula.data.Heading
import com.zirakusa.brujula.ui.BrujulaApp
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.Page
import com.zirakusa.brujula.ui.theme.Accent
import com.zirakusa.brujula.ui.theme.BrujulaTheme
import com.zirakusa.brujula.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import com.zirakusa.brujula.ui.screens.altitudeText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotsTest {
    @get:Rule val compose = createComposeRule()
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    private fun state() = CompassState(prefs).apply {
        onHeading(Heading(288f, Accuracy.HIGH))
        locationAllowed = true
        onFix(Fix(-3.606389, -79.085278, 12f))
    }

    @Test fun compassCalibrationSettingsAndMcp() {
        val state = state()
        compose.setContent { BrujulaTheme(state.themeMode, state.amoled, state.accent) { BrujulaApp(state) } }
        compose.onNodeWithText("288°").assertExists()
        compose.onNodeWithText("Oeste").assertExists()
        compose.onNodeWithText("Latitud sur").assertExists()
        compose.onNodeWithText("Longitud oeste").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-compass.png")
        state.onAccuracy(Accuracy.LOW)
        compose.onNodeWithText("Calibrar la Brújula").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-calibration.png")
        state.onAccuracy(Accuracy.HIGH)
        compose.onNodeWithText("288°").assertExists()
        compose.onNodeWithContentDescription("Ajustes").performClick()
        compose.onNodeWithText("Temas y personalización").performScrollTo().assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-settings.png")
        compose.onNodeWithText("16").performClick()
        assertEquals(16, state.points)
        // The family's settings from Stone (module familia).
        listOf("Pantalla inmersiva", "Idioma", "Conexión IPC con Gateway Hub", "Opiniones y sugerencias", "Sobre Brújula").forEach { compose.onNodeWithText(it).performScrollTo().assertExists() }
        compose.onNodeWithText("Temas y personalización").performScrollTo().performClick()
        compose.onNodeWithText("Restablecer personalización").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Atrás").performScrollTo().performClick()
        compose.onNodeWithText("Sobre Brújula").performScrollTo().assertExists()
        state.page = Page.COMPASS
        compose.onNodeWithText("Oestenoroeste").assertExists()
    }

    /** Offline position, true north, «Ir a» a saved place, the sun on the dial, and calibration with its progress. */
    @Test fun locationPlacesAndCalibration() {
        prefs.edit().clear().commit()
        val noon = java.time.ZonedDateTime.parse("2026-11-21T19:30:00Z").toInstant().toEpochMilli()        // 14:30 in Cuenca
        val state = CompassState(prefs, model = { com.zirakusa.brujula.ui.Magnetic(-3.2f, 28f) }, clock = { noon }).apply {
            onHeading(Heading(300f, Accuracy.HIGH)); locationAllowed = true
            onFix(Fix(-2.9001, -79.0059, 4f, noon - 3_000, 2560.0, "gps")); onSatellites(11, 27)
            addPlace("Coche", com.zirakusa.brujula.data.LatLon(-2.8950, -79.0102)); addPlace("Campamento", com.zirakusa.brujula.data.LatLon(-2.95, -79.2))
            goTo(0)
        }
        compose.setContent { BrujulaTheme(state.themeMode, state.amoled, state.accent) { BrujulaApp(state, com.zirakusa.brujula.ui.AppActions(now = { noon })) } }
        compose.onNodeWithText("Norte verdadero · declinación 3,2° O").assertExists()
        compose.onNodeWithText("Ir a Coche", substring = true).assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-goto.png")
        state.page = Page.LOCATION
        compose.onNodeWithText("-2.90010, -79.00590").assertExists()
        compose.onNodeWithText("11 en uso de 27").assertExists()
        compose.onNodeWithText("Parar").assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-location.png")
        compose.onNodeWithText("Mapa").performScrollTo().performClick()
        compose.onNodeWithText("Mapa de nodos").assertExists()
        compose.onNodeWithText("Coche → Campamento", substring = true).assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-node-map.png")
        state.back(); assertEquals(Page.LOCATION, state.page)
        state.openCalibration()
        state.onField(30f, 0f, 0f); state.onField(0f, 28f, 0f); state.onField(0f, 0f, 29f); state.onField(20f, 20f, 0f)
        state.onField(90f, 0f, 0f)                                                         // a magnet nearby
        compose.onNodeWithText("Movimiento", substring = true).assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-calibration-progress.png")
    }

    /** «Estados y errores»: location off says so with «Volver» and «Reintentar»; no places says what they are for. */
    @Test fun locationOffAndNoPlaces() {
        prefs.edit().clear().commit()
        val state = CompassState(prefs).apply { onHeading(Heading(10f, Accuracy.HIGH)); locationAllowed = true; locationOff = true; page = Page.LOCATION }
        var retried = 0
        compose.setContent { BrujulaTheme { BrujulaApp(state, com.zirakusa.brujula.ui.AppActions(retryLocation = { retried++ })) } }
        compose.onNodeWithText("La ubicación del teléfono está apagada").assertExists()
        compose.onNodeWithText("Volver").assertExists()
        compose.onNodeWithText("Aún no hay lugares").performScrollTo().assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-location-off.png")
        compose.onNodeWithText("Reintentar").performScrollTo().performClick()
        assertEquals(1, retried)
        state.locationOff = false                                     // turned on: searching, with the shape of what comes
        compose.onNodeWithText("Buscando satélites…").assertExists()
    }

    @Test fun askLocationPolitely() {
        val state = CompassState(prefs).apply { onHeading(Heading(3f, Accuracy.HIGH)) }
        var asked = 0
        compose.setContent { BrujulaTheme { BrujulaApp(state, com.zirakusa.brujula.ui.AppActions(askLocation = { asked++ })) } }
        compose.onNodeWithText("Norte").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-no-location.png")
        compose.onNodeWithText("Mostrar mi ubicación").performClick()
        assertEquals(1, asked)
    }

    /** El nuevo diseño con altitud: las dos reglas, en vertical y en horizontal, sin que nada tape el dial. */
    @Test fun rulersWithAltitude() {
        val state = CompassState(prefs).apply {
            onHeading(Heading(332f, Accuracy.HIGH)); locationAllowed = true
            onFix(Fix(-3.626, -79.242, 3f, altitude = 2817.0, provider = "gps")); onSatellites(11, 27)
        }
        compose.setContent { BrujulaTheme { BrujulaApp(state) } }
        compose.onNodeWithText("332°").assertExists()
        compose.onNodeWithText(altitudeText(2817.0) + " m").assertExists() // con el separador del idioma
        compose.onNodeWithText("±3 m").assertExists()
        compose.onNodeWithText("11/27").assertExists()
        compose.onNodeWithContentDescription("Regla de rumbo de 0 a 360 grados").assertExists()
        compose.onNodeWithContentDescription("Regla de altitud").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-rulers.png")
    }

    @Config(qualifiers = "es-w891dp-h411dp-land-xhdpi")
    @Test fun landscape() {
        val state = CompassState(prefs).apply {
            onHeading(Heading(318f, Accuracy.HIGH)); locationAllowed = true
            onFix(Fix(-2.7550, -78.9783, 4f, altitude = 2485.0, provider = "gps")); onSatellites(9, 21)
        }
        compose.setContent { BrujulaTheme { BrujulaApp(state) } }
        compose.onNodeWithText("318°").assertExists()
        compose.onNodeWithText("Noroeste").assertExists()
        compose.onNodeWithText(altitudeText(2485.0) + " m").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-landscape.png")
    }

    @Test fun lightThemeWithBlueAccent() {
        val state = state()
        state.changeTheme(ThemeMode.LIGHT); state.changeAccent(Accent.AZUL)
        compose.setContent { BrujulaTheme(state.themeMode, state.amoled, state.accent) { BrujulaApp(state) } }
        compose.onNodeWithText("288°").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-light.png")
        state.page = Page.SETTINGS
        compose.onNodeWithText("Temas y personalización").performScrollTo().performClick()
        compose.onNodeWithText("Oscuro").performScrollTo().performClick()
        assertEquals(ThemeMode.DARK, state.themeMode)
        compose.onNodeWithContentDescription("Verde").performScrollTo().performClick()
        assertEquals(Accent.VERDE, state.accent)
        compose.waitForIdle()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-settings-green.png")
    }

    /** 1.0.0: a touch locks the heading and the arc shows the deviation; the level in the dial; the barometer; swipe to the level. */
    @Test fun lockLevelPressureAndSwipe() {
        prefs.edit().clear().commit()
        val state = CompassState(prefs).apply {
            onHeading(Heading(100f, Accuracy.HIGH)); hasBarometer = true; onPressure(752.34f)
            onTilt(com.zirakusa.brujula.data.Tilt(0.05f, -0.03f, 1f))
        }
        compose.setContent { BrujulaTheme { BrujulaApp(state) } }
        compose.onNodeWithText("Toca la esfera para fijar el rumbo").assertExists()
        compose.onNodeWithText("100°").assertExists(); compose.onNodeWithText("E").assertExists()
        compose.onNodeWithText("752,3 hPa · altitud ≈ 2442 m").assertExists()
        compose.onNodeWithText("Inclinado 3°", substring = true).assertExists()
        compose.onNode(hasClickLabel("Fijar el rumbo")).performClick()
        assertEquals(100f, state.locked!!, 0f)
        state.onHeading(Heading(140f, Accuracy.HIGH)); state.onTilt(com.zirakusa.brujula.data.Tilt(0f, 0f, 1f))
        compose.onNodeWithText("40° a la derecha").assertExists()
        compose.onNodeWithText("Nivelado: la lectura es más exacta").assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-locked.png")
        compose.onNodeWithText("140°").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Nivel de burbuja").assertIsDisplayed()
        compose.onNodeWithText("Nivelado").assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-level.png")
        state.onTilt(com.zirakusa.brujula.data.Tilt(0.1f, 1f, 0f))                         // standing on its edge
        compose.onNodeWithText("Borde").assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-level-upright.png")
        androidx.test.espresso.Espresso.pressBack()                                       // Back on the level: to the compass
        compose.waitForIdle()
        compose.onNodeWithText("Rumbo fijado 100°", substring = true).assertIsDisplayed()
        assertEquals(Page.COMPASS, state.page)
    }

    /** A phone without a magnetometer still has the level (accelerometer only). */
    @Test fun levelWithoutMagnetometer() {
        prefs.edit().clear().commit()
        val state = CompassState(prefs).apply { hasCompass = false; onTilt(com.zirakusa.brujula.data.Tilt(0f, 0f, 1f)) }
        compose.setContent { BrujulaTheme { BrujulaApp(state) } }
        compose.onNodeWithText("Este teléfono no tiene brújula (magnetómetro).").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Nivelado").assertIsDisplayed()
    }

    /** Without an accelerometer the level says so instead of waiting forever. */
    @Test fun noAccelerometerIsSaid() {
        prefs.edit().clear().commit()
        val state = CompassState(prefs).apply { hasCompass = false; hasLevel = false }
        compose.setContent { BrujulaTheme { BrujulaApp(state) } }
        compose.onNodeWithText("Este teléfono no tiene brújula (magnetómetro).").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Este teléfono no tiene acelerómetro: el nivel no puede funcionar.").assertIsDisplayed()
    }

    /** No barometer is said plainly; the phone's location off offers «Activar ubicación»; «Brújula calibrada» shows. */
    @Test fun noBarometerLocationOffAndCalibrated() {
        prefs.edit().clear().commit()
        val state = CompassState(prefs).apply { onHeading(Heading(200f, Accuracy.HIGH)); locationAllowed = true; locationOff = true }
        var opened = 0
        compose.setContent { BrujulaTheme { BrujulaApp(state, com.zirakusa.brujula.ui.AppActions(openLocationSettings = { opened++ })) } }
        compose.onNodeWithText("Este teléfono no tiene barómetro", substring = true).assertExists()
        compose.onNodeWithText("Activar ubicación").performClick()
        assertEquals(1, opened)
        state.onAccuracy(Accuracy.LOW); state.onAccuracy(Accuracy.HIGH)
        compose.onNodeWithText("Brújula calibrada").assertExists()
        compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/brujula-calibrated.png")
    }

    /** Wide screens (600 dp and more, here a tablet upright) use the side-by-side layout. */
    @Config(qualifiers = "es-w800dp-h1280dp-xhdpi")
    @Test fun tabletUsesTheWideLayout() {
        val state = state().apply { hasBarometer = true; onPressure(1013.25f) }
        compose.setContent { BrujulaTheme { BrujulaApp(state) } }
        compose.onNodeWithText("288°").assertExists()
        compose.onNodeWithText("1013,3 hPa · altitud ≈ 0 m").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/brujula-tablet.png")
    }

    private fun hasClickLabel(label: String) = androidx.compose.ui.test.SemanticsMatcher("onClickLabel = $label") {
        it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label == label
    }
}
