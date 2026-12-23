package com.zirakusa.brujula

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.zirakusa.brujula.data.Ask
import com.zirakusa.brujula.data.Asked
import com.zirakusa.brujula.data.LocationPass
import com.zirakusa.brujula.data.MapValues
import com.zirakusa.brujula.data.Requests
import com.zirakusa.brujula.data.SharedValues
import com.zirakusa.brujula.mcp.CompassTools
import com.zirakusa.brujula.ui.AskEnd
import com.zirakusa.brujula.ui.BrujulaApp
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.Page
import com.zirakusa.brujula.ui.theme.BrujulaTheme
import com.zirakusa.familia.hub.HubAsk
import com.zirakusa.familia.hub.HubIpc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Attacks on every door of Brújula 1.1.1: what the AI asks, other apps' orders and the update. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")
class DoorsTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()
    private val values by lazy { SharedValues(app) }
    private val where = Ask(CompassTools.PLACE)
    private fun state(kv: com.zirakusa.brujula.data.KeyValues, clock: () -> Long = System::currentTimeMillis) =
        CompassState(app.getSharedPreferences("ajustes", Context.MODE_PRIVATE), clock = clock, kv = kv)

    @Before fun start() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test fun theNotificationSaysNothingAndHasNoButtons() {
        assertEquals(Asked.WAITING, AskNotes.propose(app, where))
        val n = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single(); assertNull(n.actions)
        val opens = shadowOf(n.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, opens.component!!.className); assertEquals(setOf(MainActivity.ASK), opens.extras!!.keySet())
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS); assertEquals(Asked.SILENT, AskNotes.propose(app, where))
        assertFalse(LocationPass(values).open)
    }

    @Test fun fewRequestsInAWhile() {
        val r = Requests(MapValues()) { 1_000L }
        for (i in 1..Requests.RECENT) assertNotNull(r.add(where)); assertNull(r.add(where)); assertEquals(1, r.pending().size)
    }

    /** Only the tap opens the position, for ten minutes, and the clock put back gives no more. */
    @Test fun onlyTheTapSharesThePositionAndForAWhile() {
        var now = 1_000_000L; val kv = MapValues(); val state = state(kv) { now }; val pass = LocationPass(kv) { now }
        val ends = mutableListOf<AskEnd>(); state.asks.onEnd = { ends += it }
        compose.setContent { BrujulaTheme(state.themeMode, state.amoled, state.accent) { BrujulaApp(state) } }
        val first = Requests(kv) { now }.add(where)!!; compose.onNodeWithText("Confirmar").assertDoesNotExist(); assertFalse(pass.open)
        state.asks.review(first.id); compose.waitForIdle()
        compose.onNodeWithText("Arka pide saber dónde estás. Si confirmas, durante 10 minutos podrá leer:").assertIsDisplayed(); compose.onNodeWithText("Las coordenadas de «Mis lugares»").assertIsDisplayed()
        compose.onNodeWithText("No").performClick(); compose.waitForIdle(); assertFalse(pass.open)
        val second = Requests(kv) { now }.add(where)!!; state.asks.review(second.id); compose.waitForIdle()
        compose.onNodeWithText("Confirmar").performClick(); compose.waitForIdle(); assertTrue(pass.open); assertEquals(listOf(AskEnd.DONE), ends)
        assertEquals(10 * 60_000L, LocationPass.WINDOW)                                                // what the question says
        now += LocationPass.WINDOW - 1; assertTrue(pass.open); now += 1; assertFalse(pass.open); now -= 60_000; assertFalse(pass.open)
        state.asks.review(second.id); assertNull(state.asks.shown); assertEquals(AskEnd.GONE, ends.last())
        // A request that isn't exactly the known one is never shown.
        val odd = Requests(kv) { now }.add(where.copy(args = "{\"minutes\":9999}"))!!; state.asks.review(odd.id); assertNull(state.asks.shown); assertEquals(AskEnd.CHANGED, ends.last())
        pass.give(); now -= 1; assertFalse(pass.open)
    }

    @Test fun ordersFromOutsideOnlyShow() {
        values.put("asked_notifications", "1"); assertEquals(Asked.WAITING, AskNotes.propose(app, where)); val id = Requests(values).pending().single().id
        for (i in listOf(Intent(), Intent("com.zirakusa.gatewayhub.action.APP").putExtra("page", "LOCATION"), Intent().putExtra(MainActivity.ASK, "x"),
            Intent().putExtra(MainActivity.ASK, id).putExtra("confirm", true), Intent().putExtra(HubAsk.OPEN, true),
            Intent().putExtra(MainActivity.ASK, id).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))) {
            val c = Robolectric.buildActivity(MainActivity::class.java, i.setClass(app, MainActivity::class.java)).setup(); ShadowLooper.idleMainLooper()
            val s = MainActivity::class.java.getDeclaredField("state").apply { isAccessible = true }.get(c.get()) as CompassState
            assertTrue(s.page == Page.COMPASS || s.page == Page.SETTINGS); assertFalse(LocationPass(values).open); assertFalse(HubIpc.enabled)
            assertNull(shadowOf(c.get()).nextStartedActivity); assertEquals(1, Requests(values).pending().size); c.pause().stop().destroy()
        }
    }

    /** Coming from 1.1.0 with the switch on: off, said once, and only the person turns it on. */
    @Test fun theUpdateTurnsItOff() {
        app.getSharedPreferences("hub_ipc", 0).edit().clear().putBoolean("enabled", true).commit()
        HubIpc.javaClass.getDeclaredField("prefs").apply { isAccessible = true }.set(HubIpc, null)
        HubIpc.load(app); assertFalse(HubIpc.enabled); assertNotNull(HubIpc.notice)
        val state = state(MapValues()); compose.setContent { BrujulaTheme(state.themeMode, state.amoled, state.accent) { BrujulaApp(state) } }
        compose.onNodeWithText("Entendido").performClick(); compose.waitForIdle(); assertNull(HubIpc.notice)
        state.openHub = true; state.page = Page.SETTINGS; compose.waitForIdle()
        compose.onNodeWithText("Solo tú puedes encenderlo", substring = true).assertExists(); assertFalse(HubIpc.enabled)
    }
}
