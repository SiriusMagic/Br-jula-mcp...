package com.zirakusa.brujula.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zirakusa.brujula.R
import com.zirakusa.familia.LocalFamiliaColors
import com.zirakusa.familia.ui.GuardTouches

/** What the AI asked, whole: [title], what it does ([text]) and everything it touches ([lines]). Only a tap here does it. */
@Composable fun AskCard(title: String, text: String, lines: List<String>, onClose: () -> Unit, onAnswer: (Boolean) -> Unit) {
    val c = LocalFamiliaColors.current
    Dialog(onClose) {
        GuardTouches()
        Column(Modifier.clip(RoundedCornerShape(28.dp)).background(c.card).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, fontSize = 20.sp, color = c.text)
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Text(text, color = c.muted, fontSize = 15.sp) }
                items(lines) { Text(plain(it), color = c.text, fontSize = 16.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton({ onAnswer(false) }, Modifier.weight(1f)) { Text(stringResource(R.string.ask_no), color = c.text) }
                TextButton({ onAnswer(true) }, Modifier.weight(1f)) { Text(stringResource(R.string.ask_confirm), color = c.accentText) }
            }
        }
    }
}

/** A text from outside can't dress up the question: one line, without the invisible characters that hide or turn letters around. */
internal fun plain(text: String) = text.map { if (it.isWhitespace()) ' ' else it }
    .filter { !it.isISOControl() && Character.getType(it) != Character.FORMAT.toInt() }.joinToString("").replace(Regex(" +"), " ").trim()

/** «Arka quiere saber dónde estás»: what it would read, and for how long. */
@Composable fun AskDialog(state: com.zirakusa.brujula.ui.CompassState) {
    val ask = state.asks.shown ?: return
    AskCard(stringResource(R.string.ask_title), stringResource(R.string.ask_place),
        listOf(stringResource(R.string.ask_place_here), stringResource(R.string.ask_place_saved)), state.asks::close) { state.answer(ask, it) }
}
