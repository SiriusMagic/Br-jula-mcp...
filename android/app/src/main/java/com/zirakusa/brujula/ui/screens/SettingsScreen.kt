package com.zirakusa.brujula.ui.screens

import com.zirakusa.brujula.IconCard
import com.zirakusa.familia.hub.HubIpc
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.Accent
import com.zirakusa.brujula.ui.theme.LookDefaults
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.ThemeMode
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.ColumnScope
import com.zirakusa.familia.ui.FamiliaPage
import com.zirakusa.familia.ui.FamiliaPageScreen
import com.zirakusa.familia.ui.FamiliaSettingsRows
import com.zirakusa.familia.ui.FamiliaMcp
import com.zirakusa.familia.ui.LookPage
import com.zirakusa.familia.ui.ThemeChoices
import com.zirakusa.familia.ui.AccentChoices

/**
 * «Ajustes»: Rumbos (8 o 16), «Vibrar cada 30°» and Calibrar, then the family's settings from Stone (module `familia`): Temas y
 * personalización (with «Negro puro»), Pantalla inmersiva, Idioma, Conexión IPC con Gateway Hub, Opiniones y sugerencias and
 * Sobre Brújula.
 */
@Composable fun SettingsScreen(state: CompassState, onCalibrate: () -> Unit, onBack: () -> Unit) {
    var page by rememberSaveable { mutableStateOf<FamiliaPage?>(null) }
    // Arka asked for the connection: its page, where only the person turns it on.
    androidx.compose.runtime.LaunchedEffect(state.openHub) { if (state.openHub) { page = FamiliaPage.HUB; state.openHub = false } }
    page?.let { shown ->
        FamiliaPageScreen(shown, { page = it }) { AppLook(state) }
        return
    }
    Column(Modifier.fillMaxSize().background(CompassColors.Background).systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TitleBar(stringResource(R.string.settings), onBack)
        Group {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.points), fontSize = 18.sp)
                Text(stringResource(R.string.points_hint), color = CompassColors.Muted, fontSize = 14.sp)
                Segmented(listOf("8", "16"), if (state.points == 16) 1 else 0) { state.changePoints(if (it == 1) 16 else 8) }
            }
        }
        Group {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.ticks), fontSize = 18.sp)
                    Text(stringResource(R.string.ticks_hint), color = CompassColors.Muted, fontSize = 14.sp)
                }
                Switch(state.ticks, state::changeTicks, colors = SwitchDefaults.colors(checkedTrackColor = CompassColors.Accent,
                    checkedThumbColor = CompassColors.OnAccent))
            }
        }
        Group { Item(stringResource(R.string.calibrate), stringResource(R.string.calibrate_hint), onCalibrate) }
        val status = stringResource(if (HubIpc.enabled) com.zirakusa.familia.R.string.familia_hub_status_on else R.string.mcp_status_off)
        FamiliaSettingsRows({ page = it }, FamiliaMcp(HubIpc.enabled, status, ipc = true) { page = FamiliaPage.HUB })
    }
}

/**
 * Ajustes › Temas y personalización: the family's page (module `familia`, copied from Stone) with the compass's themes,
 * «Negro puro» (AMOLED), its accents (plus Stone's «Mío») and icon. «Restablecer» brings back DARK, AMOLED and ROJO.
 */
@Composable private fun ColumnScope.AppLook(state: CompassState) = LookPage(
    theme = {
        ThemeChoices(listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
            state.themeMode.ordinal) { state.changeTheme(ThemeMode.entries[it]) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.amoled), fontSize = 16.sp)
                Text(stringResource(R.string.amoled_hint), color = CompassColors.Muted, fontSize = 14.sp)
            }
            Switch(state.amoled, state::changeAmoled, colors = SwitchDefaults.colors(checkedTrackColor = CompassColors.Accent,
                checkedThumbColor = CompassColors.OnAccent))
        }
    },
    accent = { AccentChoices(Accent.entries.map { it.color }, Accent.entries.map { stringResource(accentNames.getValue(it)) }, state.accent.ordinal) {
        state.changeAccent(Accent.entries[it])
    } },
    icon = { IconCard(CompassColors.Card, CompassColors.Text, CompassColors.Muted, CompassColors.Accent) },
    onReset = { state.changeTheme(ThemeMode.DARK); state.changeAmoled(LookDefaults.AMOLED); state.changeAccent(LookDefaults.accent) })

private val accentNames = mapOf(
    Accent.ROJO to R.string.accent_red, Accent.NARANJA to R.string.accent_orange, Accent.AMARILLO to R.string.accent_yellow,
    Accent.VERDE to R.string.accent_green, Accent.AZUL to R.string.accent_blue, Accent.MORADO to R.string.accent_purple,
)
