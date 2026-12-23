package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.TurnCounter
import com.zirakusa.brujula.data.TurnPhase
import com.zirakusa.brujula.data.TurnSource
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts

/** «Giro», for sport: choose how much and which way, then «Empezar» and only the huge number stays ([TurnRun]). */
@Composable fun TurnScreen(state: CompassState, onBack: () -> Unit) {
    val phase by remember(state) { derivedStateOf { state.turn.phase } }
    Column(Modifier.fillMaxSize().background(CompassColors.Background).systemBarsPadding()) {
        if (phase != TurnPhase.IDLE) { TurnRun(state, phase); return@Column }
        Box(Modifier.padding(16.dp)) { TitleBar(stringResource(R.string.turn_title), onBack) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.turn_intro), color = CompassColors.Muted, fontSize = 15.sp)
            Choice(stringResource(R.string.turn_goal), TurnCounter.GOALS.map { it?.let { g -> "$g°" } ?: stringResource(R.string.turn_free) },
                TurnCounter.GOALS.indexOf(state.turnGoal)) { state.changeTurn(goal = TurnCounter.GOALS[it]) }
            if (state.turnGoal != null) {
                Choice(stringResource(R.string.turn_side), listOf("←  " + stringResource(R.string.turn_left), stringResource(R.string.turn_right) + "  →"),
                    if (state.turnSide < 0) 0 else 1) { state.changeTurn(side = if (it == 0) -1 else 1) }
                Group {
                    Toggle(stringResource(R.string.turn_repeat), stringResource(R.string.turn_repeat_hint), state.turnRepeat) { state.changeTurn(repeat = it) }
                    Toggle(stringResource(R.string.turn_sound), stringResource(R.string.turn_sound_hint), state.turnSound) { state.changeTurn(sound = it) }
                }
            }
            sourceNotice(state.turnSource)?.let { Text(it, color = CompassColors.Pending, fontSize = 14.sp) }
            Text(stringResource(R.string.turn_disclaimer), Modifier.padding(bottom = 8.dp), color = CompassColors.Muted, fontSize = 13.sp)
        }
        if (state.turnSource != TurnSource.NONE)
            BigButton(stringResource(R.string.turn_start), CompassColors.Accent, CompassColors.OnAccent, Modifier.padding(16.dp).fillMaxWidth()) { state.startTurn() }
    }
}

/** Said when the turn is measured with the compass, or cannot be measured at all. */
@Composable fun sourceNotice(source: TurnSource) = when (source) {
    TurnSource.GAME -> null
    TurnSource.COMPASS -> stringResource(R.string.turn_by_compass)
    TurnSource.NONE -> stringResource(R.string.turn_none)
}

@Composable private fun Choice(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, fontSize = 16.sp, fontFamily = CompassFonts.Label)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Text(label, Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) CompassColors.Accent else CompassColors.Card)
                .selectable(on, role = Role.RadioButton) { onSelect(i) }.heightIn(min = 56.dp).padding(vertical = 17.dp, horizontal = 2.dp),
                color = if (on) CompassColors.OnAccent else CompassColors.Text, fontSize = 16.sp, fontFamily = CompassFonts.Label, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable private fun Toggle(title: String, hint: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 17.sp)
            Text(hint, color = CompassColors.Muted, fontSize = 13.sp)
        }
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = CompassColors.Accent, checkedThumbColor = CompassColors.OnAccent))
    }

/** Easy to hit while moving. */
@Composable fun BigButton(label: String, back: Color, ink: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Text(label, modifier.clip(RoundedCornerShape(22.dp)).background(back).clickable(role = Role.Button, onClick = onClick).padding(vertical = 22.dp),
        color = ink, fontSize = 21.sp, fontFamily = CompassFonts.Label, textAlign = TextAlign.Center, maxLines = 1)
