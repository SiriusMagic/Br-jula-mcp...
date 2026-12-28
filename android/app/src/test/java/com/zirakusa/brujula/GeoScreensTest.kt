package com.zirakusa.brujula

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.zirakusa.brujula.data.Fix
import com.zirakusa.brujula.data.Reading
import com.zirakusa.brujula.data.Rock
import com.zirakusa.brujula.data.RockPlane
import com.zirakusa.brujula.data.Structure
import com.zirakusa.brujula.geo.Mean
import com.zirakusa.brujula.geo.MeasureUi
import com.zirakusa.brujula.geo.RockFiles
import com.zirakusa.brujula.geo.RockLook
import com.zirakusa.brujula.ui.CompassState
import com.zirakusa.brujula.ui.Page
import com.zirakusa.brujula.ui.screens.*
import com.zirakusa.brujula.ui.theme.BrujulaTheme
import com.zirakusa.stonegeo.core.Live
import com.zirakusa.stonegeo.core.North
import com.zirakusa.stonegeo.core.PlottedPlane
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The screens of «Geología». The engine only exists for phones, so here they show what it really wrote on a PC
 * (geologia.jsonl and geologia-red.json).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GeoScreensTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun resource(name: String) = checkNotNull(javaClass.getResource("/$name")).readText()
    private val rocks = resource("geologia.jsonl").lines().filter { it.isNotBlank() }.map { Rock(JSONObject(it)) }
    private val planes = JSONArray(resource("geologia-red.json")).let { a -> List(a.length()) { i ->
        fun point(p: JSONArray) = p.getDouble(0).toFloat() to p.getDouble(1).toFloat()
        a.getJSONObject(i).let { o -> PlottedPlane(point(o.getJSONArray("pole")), o.getJSONArray("arc").let { arc -> List(arc.length()) { point(arc.getJSONArray(it)) } }) }
    } }
    private fun show(part: GeoPart, name: String, content: @Composable ColumnScope.() -> Unit) {
        compose.setContent { BrujulaTheme { GeoFrame(part, {}, {}, content) } }
        onView(isRoot()).captureRoboImage("build/screenshots/geo-$name.png")
    }
    private val live = Live(86.1f, 30f, 176.1f, 12f, 4f, 27.2f, North.COMPASS, 0f, 0f, 0.01f)

    @Test fun measuringByHoldingTheButton() {
        var ui by mutableStateOf(MeasureUi(live = live, fix = Fix(-4.0, -79.2, 4f), utm = "17S 699843 9557654", declination = -3.92))
        val done = mutableListOf<String>()
        show(GeoPart.MEASURE, "medir") { MeasureContent(ui, true, MeasureActions(begin = { done += "begin"; ui = ui.copy(holding = true, live = live.copy(progress = 0.6f)) }, end = { done += "end"; ui = ui.copy(holding = false) },
            prepare = { done += "prepare" }, write = { s, o, n -> ui = ui.copy(structure = s, overturned = o, notes = n) }, save = { done += "save" }, discard = { done += "discard" })) }
        compose.onNodeWithText("086°").assertIsDisplayed(); compose.onNodeWithText("176°").assertIsDisplayed()
        compose.onNodeWithText("Permitir ubicación").assertDoesNotExist()
        compose.onNodeWithText("Ir a «Preparar»").performClick()
        compose.onNodeWithText("Mantén pulsado para medir").performTouchInput { down(center) }
        compose.onNodeWithText("Quieto…").assertIsDisplayed(); onView(isRoot()).captureRoboImage("build/screenshots/geo-midiendo.png")
        compose.onNodeWithText("Quieto…").performTouchInput { up() }
        assertEquals(listOf("prepare", "begin", "end"), done)

        val taken = rocks.take(2).map { it.reading!! }
        ui = ui.copy(taken = taken, mean = Mean(RockPlane(23.0, 43.0), 2.4), calibrated = true)
        compose.onNodeWithText("Promedio de 2: N23°E / 43°SE, dispersión 2,4°").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Estrato volcado").performScrollTo().performClick(); assertTrue(ui.overturned)
        onView(isRoot()).captureRoboImage("build/screenshots/geo-medida.png")
        compose.onNodeWithText("Falla").performScrollTo().performClick(); assertEquals(Structure.FAULT, ui.structure)
        compose.onNodeWithText("Lineación").performScrollTo().performClick(); compose.onNodeWithText("Estrato volcado").assertDoesNotExist()
        compose.onNodeWithText("Guardar").performScrollTo().performClick(); compose.onNodeWithText("Descartar").performClick()
        assertEquals(listOf("save", "discard"), done.takeLast(2))
    }

    /** Every warning the engine can give is said in words, and without north only the dip is shown. */
    @Test fun warningsAndNoNorth() {
        val keys = listOf("moved", "magnetic_disturbance", "north_carried", "north_old", "no_north", "no_declination", "model_expired", "needs_calibration", "near_horizontal", "near_vertical", "underside", "gravity_off")
        assertEquals(keys.size, keys.mapNotNull(::flagText).toSet().size); assertEquals(null, flagText("otra"))
        val r = Reading(JSONObject().put("dip", 41.2).put("plane", JSONObject.NULL).put("grade", "poor").put("flags", JSONArray(keys)))
        show(GeoPart.MEASURE, "sin-norte") { MeasureContent(MeasureUi(hasCompass = false, live = live.copy(strike = null, dipDirection = null, north = North.NONE), taken = listOf(r)), false, MeasureActions()) }
        compose.onNodeWithText("Este teléfono no tiene brújula: solo mide el buzamiento").assertIsDisplayed()
        compose.onNodeWithText("Buzamiento 41°").performScrollTo().assertIsDisplayed(); compose.onNodeWithText("Medida mala: repítela").assertExists()
        compose.onNodeWithText("Tomar norte aquí").assertDoesNotExist()
    }

    @Test fun logStereonetAndExport() {
        var only by mutableStateOf<Structure?>(null); var opened: Rock? = null; val out = mutableListOf<Export>()
        show(GeoPart.LOG, "registro") { LogContent(LogUi(rocks, planes), only, { only = it }, { opened = it }) { out += it } }
        Export.entries.forEach { e -> compose.onAllNodesWithText(context.getString(e.label)).let { it[it.fetchSemanticsNodes().lastIndex] }.performScrollTo().performClick() }
        assertEquals(Export.entries.toList(), out)
        compose.onNodeWithText("Estrato").performScrollTo().performClick(); assertEquals(Structure.BEDDING, only)
        val first = rocks.first { it.structure == Structure.BEDDING }
        compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { repeat(2) { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -600f)); up() } }
        compose.onAllNodes(hasText(first.id, substring = true)).onFirst().performClick()
        assertEquals(first.id, opened?.id)
    }

    @Test fun emptyLog() { show(GeoPart.LOG, "registro-vacio") { LogContent(LogUi(emptyList(), emptyList()), null, {}, {}, {}) }; compose.onNodeWithText("Aquí salen tus medidas y fotos guardadas.").assertIsDisplayed() }

    @Test fun oneRecordIsEditedAndDeletedAfterAsking() {
        val rock = rocks.first { it.structure == Structure.BEDDING }; val done = mutableListOf<String>()
        compose.setContent { BrujulaTheme { RockDialog(rock, { s, over, name, notes -> done += "$s $over $name" }, { done += "deleted" }, utm = { _, _ -> "17S 700000 9557000" }) {} } }
        compose.onNodeWithText("Dirección de un corte, en grados").performScrollTo().performTextInput("113")
        compose.onNodeWithText("En ese corte se ve buzar 43°").performScrollTo().assertIsDisplayed()
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/screenshots/geo-ficha.png")
        compose.onNodeWithText("Falla").performScrollTo().performClick()
        compose.onNodeWithText("Nombre de la roca, si lo sabes").performScrollTo().performTextInput("lutita")
        compose.onNodeWithText("Guardar").performClick(); assertEquals(listOf("FAULT false lutita"), done)
        compose.onNodeWithText("Borrar").performClick(); compose.onNodeWithText("¿Borrar ${rock.id}?").assertIsDisplayed(); assertFalse("deleted" in done)
        compose.onNodeWithText("Borrar").performClick(); assertTrue("deleted" in done)
    }

    @Test fun rockPhoto() {
        val texture = JSONObject().put("grain_px", 18.0).put("grain_mm", 1.25).put("banding", 0.5).put("banding_angle", 40.0).put("contrast", 0.26).put("flags", JSONArray(listOf("blurry")))
        val photo = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF7A6A55.toInt()) }
        var note by mutableStateOf(PhotoNote())
        show(GeoPart.PHOTO, "roca") { PhotoContent(RockLook(photo, texture, true, "granito" to 0.91), note, false, null, PhotoActions(write = { note = it })) }
        compose.onNodeWithText("Se parece a tus fotos de «granito» (91 %)").assertIsDisplayed(); compose.onNodeWithText("Grano: 1,25 mm").assertExists()
        compose.onNodeWithText("Con bandas, a 40° en la foto").assertExists(); compose.onNodeWithText("• Foto movida o desenfocada").assertExists()
        compose.onNodeWithText("Milímetros del lado corto de la foto (opcional)").performScrollTo().performTextInput("2a5,0"); assertEquals("25,0", note.side)
    }

    @Test fun preparing() {
        var ui by mutableStateOf(PrepareUi(eight = 0.4)); var read = 0
        show(GeoPart.PREPARE, "preparar") { PrepareContent(ui, PrepareActions(read = { read++ })) }
        compose.onNodeWithText("Listo").assertIsNotEnabled(); compose.onNodeWithText("Leer").assertIsNotEnabled()
        ui = PrepareUi(calibrated = true, turned = true)
        compose.onNodeWithText("Repetir").assertIsDisplayed(); compose.onNodeWithText("Ahora gíralo media vuelta en el mismo sitio, sin levantarlo, y toca Leer otra vez.").assertIsDisplayed()
        compose.onNodeWithText("Leer").performClick(); assertEquals(1, read)
    }

    /** The card is only where the engine runs, and back returns to the compass. */
    @Test fun theCardOnlyWhereItRuns() {
        val state = CompassState(context.getSharedPreferences("ajustes", Context.MODE_PRIVATE))
        var page by mutableStateOf(0)
        compose.setContent { BrujulaTheme { androidx.compose.runtime.key(page) { ToolCards(state, {}) } } }
        compose.onNodeWithText("Geología").assertDoesNotExist()
        state.hasGeology = true; page++
        compose.onNodeWithText("Geología").performClick()
        assertEquals(Page.GEOLOGY, state.page); assertTrue(state.back()); assertEquals(Page.COMPASS, state.page)
        // The first ABI decides: a PC that also runs ARM through a translator doesn't get it.
        for ((abis, runs) in listOf(listOf("arm64-v8a", "armeabi-v7a") to true, listOf("armeabi-v7a") to true, listOf("x86_64", "arm64-v8a") to false, emptyList<String>() to false)) {
            org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build::class.java, "SUPPORTED_ABIS", abis.toTypedArray())
            assertEquals(abis.toString(), runs, com.zirakusa.brujula.geo.GeoDesk.offered)
        }
    }

    /** Only the photo folder and the file being shared can be lent. */
    @Test fun lendsNothingElse() {
        val photo = File(context.filesDir, "geology/photos/R-1.jpg")
        assertEquals("content://${context.packageName}.geology/photos/R-1.jpg", RockFiles.uri(context, photo).toString())
        for (other in listOf(File(context.filesDir, "geology/log.jsonl"), File(context.filesDir, "x"), File(context.cacheDir, "x")))
            assertTrue(other.path, runCatching { RockFiles.uri(context, other) }.isFailure)
        val provider = context.packageManager.resolveContentProvider(context.packageName + ".geology", 0)!!
        assertFalse(provider.exported)
    }
}
