package com.zirakusa.brujula.ui

import androidx.compose.runtime.Composable
import com.zirakusa.brujula.ui.screens.CalibrationScreen
import com.zirakusa.brujula.ui.screens.CompassPager
import com.zirakusa.brujula.ui.screens.SettingsScreen

/** What the screens ask the phone for (the activity gives the real ones; tests leave them empty). */
class AppActions(val askLocation: () -> Unit = {},
    val copyText: (String) -> Unit = {}, val now: () -> Long = System::currentTimeMillis,
    /** «Reintentar» when the phone's location was off: look again and listen again. */
    val retryLocation: () -> Unit = {},
    /** «Activar ubicación»: Android's location settings, when the phone's location is off. */
    val openLocationSettings: () -> Unit = {})

/** One page at a time: the compass (with «Alineación» a swipe away), «Ubicación», «Giro», «Geología», «Calibrar la Brújula», Ajustes or Modo MCP. */
@Composable fun BrujulaApp(state: CompassState, actions: AppActions = AppActions()) {
    com.zirakusa.brujula.ui.screens.AskDialog(state)
    when (state.page) {
        Page.COMPASS -> CompassPager(state, actions) { state.page = Page.SETTINGS }
        Page.LOCATION -> com.zirakusa.brujula.ui.screens.LocationScreen(state, actions.askLocation, actions.copyText, actions.now, actions.retryLocation) { state.page = Page.COMPASS }
        Page.NODE_MAP -> com.zirakusa.brujula.ui.screens.NodeMapScreen(state) { state.page = Page.LOCATION }
        Page.TURN -> com.zirakusa.brujula.ui.screens.TurnScreen(state) { state.back() }
        Page.GEOLOGY -> com.zirakusa.brujula.ui.screens.GeoScreen(state, actions) { state.back() }
        Page.CALIBRATION -> CalibrationScreen(state, state::closeCalibration)
        Page.SETTINGS -> SettingsScreen(state, onCalibrate = { state.openCalibration(Page.SETTINGS) }) {
            state.page = Page.COMPASS
        }
    }
}
