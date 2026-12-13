package com.zirakusa.brujula.ui

import androidx.compose.runtime.Composable
import com.zirakusa.brujula.ui.screens.CalibrationScreen
import com.zirakusa.brujula.ui.screens.CompassScreen
import com.zirakusa.brujula.ui.screens.SettingsScreen

/** What the screens ask the phone for (the activity gives the real ones; tests leave them empty). */
class AppActions(val askLocation: () -> Unit = {}, val openArka: () -> Unit = {},
    val copyText: (String) -> Unit = {}, val now: () -> Long = System::currentTimeMillis,
    /** «Reintentar» when the phone's location was off: look again and listen again. */
    val retryLocation: () -> Unit = {})

/** One page at a time: the compass, «Ubicación», «Calibrar la Brújula», Ajustes or Modo MCP. */
@Composable fun BrujulaApp(state: CompassState, actions: AppActions = AppActions()) = when (state.page) {
    Page.COMPASS -> CompassScreen(state, actions.askLocation) { state.page = Page.SETTINGS }
    Page.LOCATION -> com.zirakusa.brujula.ui.screens.LocationScreen(state, actions.askLocation, actions.copyText, actions.now, actions.retryLocation) { state.page = Page.COMPASS }
    Page.NODE_MAP -> com.zirakusa.brujula.ui.screens.NodeMapScreen(state) { state.page = Page.LOCATION }
    Page.CALIBRATION -> CalibrationScreen(state, state::closeCalibration)
    Page.SETTINGS -> SettingsScreen(state, onMcp = actions.openArka, onCalibrate = { state.openCalibration(Page.SETTINGS) }) {
        state.page = Page.COMPASS
    }
}
