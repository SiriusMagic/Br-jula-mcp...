package com.zirakusa.brujula.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.ui.AppActions
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.theme.CompassColors
import com.zirakusa.brujula.ui.theme.CompassFonts
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * The main screen: the top bar, then two pages side by side (swipe): the compass and «Alineación», with two dots
 * saying which one shows; Back on the second returns to the compass. «Brújula calibrada» appears under the top bar for 2 s when the calibration closed by itself.
 */
@Composable fun CompassPager(state: CompassState, actions: AppActions, onSettings: () -> Unit) {
    val pager = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    // Back on «Alineación» returns to the compass page (the app only closes from the compass).
    BackHandler(pager.currentPage != 0) { scope.launch { pager.animateScrollToPage(0) } }
    LaunchedEffect(pager.settledPage) { state.aligning = pager.settledPage == 1 }
    LaunchedEffect(state.calibratedNotice) { if (state.calibratedNotice) { delay(NOTICE_MS); state.dismissCalibrated() } }
    FrameLoop(state)
    Box(Modifier.fillMaxSize().background(CompassColors.Background).systemBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            CompassTopBar(onSettings)
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                if (page == 0) CompassScreen(state, actions) { scope.launch { pager.animateScrollToPage(1) } } else AlignmentScreen(state)
            }
            Dots(pager.currentPage)
        }
        AnimatedVisibility(state.calibratedNotice, Modifier.align(Alignment.TopCenter).padding(top = 64.dp),
            enter = fadeIn(), exit = fadeOut()) {
            Text(stringResource(R.string.calibrated_notice), Modifier.clip(RoundedCornerShape(20.dp)).background(CompassColors.Guide)
                .padding(horizontal = 18.dp, vertical = 10.dp), color = CompassColors.Background, fontSize = 15.sp, fontFamily = CompassFonts.Label)
        }
    }
}

/**
 * Moves the drawing on every frame while the phone turns; once it has settled it asks for no more frames until a reading
 * changes something. The frames stop with the screen, so nothing is spent out of sight.
 */
@Composable fun FrameLoop(state: CompassState) = LaunchedEffect(state) {
    while (true) {
        val seen = state.readings
        if (!withFrameNanos { state.frame(it) }) snapshotFlow { state.readings }.first { it != seen }
    }
}

@Composable private fun Dots(current: Int) {
    val label = stringResource(R.string.page_of, current + 1, 2)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        repeat(2) { i ->
            Box(Modifier.size(if (i == current) 9.dp else 7.dp).clip(CircleShape)
                .background(if (i == current) CompassColors.Accent else CompassColors.Tick))
        }
    }
}

private const val NOTICE_MS = 2_000L
