package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.data.TurnPhase
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.Page
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import kotlin.math.roundToInt

/** Under the dial: the small cards that open «Alineación» (with its dot and what is missing) «Giro» and, where its engine runs, «Geología». */
@Composable fun ToolCards(state: CompassState, onAlign: () -> Unit, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val g = state.guidance
        ToolCard(stringResource(R.string.align_title), g?.let { guidanceSteps(it)[0] } ?: stringResource(if (state.hasLevel) R.string.level_waiting else R.string.align_none),
            when { g == null -> CompassColors.Tick; g.aligned -> CompassColors.Guide; else -> CompassColors.Pending }, Modifier.weight(1f).fillMaxHeight(), onAlign)
        val turned by remember(state) { derivedStateOf { state.turn.takeIf { it.phase != TurnPhase.IDLE }?.degrees?.roundToInt() } }
        ToolCard(stringResource(R.string.turn_title), turned?.let { turnedText(it) } ?: stringResource(R.string.turn_card),
            if (turned != null) CompassColors.Pending else CompassColors.Accent, Modifier.weight(1f).fillMaxHeight()) { state.page = Page.TURN }
    }
    if (state.hasGeology) ToolCard(stringResource(R.string.geo_title), stringResource(R.string.geo_card), CompassColors.Accent, Modifier.fillMaxWidth()) { state.page = Page.GEOLOGY }
}

@Composable private fun ToolCard(title: String, line: String, dot: Color, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(CompassColors.Card).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(dot)
            Text(title, color = CompassColors.Text, fontSize = 14.sp, fontFamily = CompassFonts.Label, maxLines = 1)
        }
        Text(line, color = CompassColors.Muted, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
