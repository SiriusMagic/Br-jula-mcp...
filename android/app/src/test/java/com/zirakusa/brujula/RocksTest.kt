package com.zirakusa.brujula

import com.zirakusa.brujula.data.Rock
import com.zirakusa.brujula.data.RockBook
import com.zirakusa.brujula.data.RockLine
import com.zirakusa.brujula.data.RockPlane
import com.zirakusa.brujula.data.Structure
import com.zirakusa.brujula.geo.RockPhotos
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The geology log and its geometry, with a log written by the real engine (geologia.jsonl, simulated measurements). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RocksTest {
    @get:Rule val temp = TemporaryFolder()
    private val sample = checkNotNull(javaClass.getResource("/geologia.jsonl")).readText()
    private fun book(text: String = sample) = RockBook(temp.newFolder()).also { b -> text.lines().filter { it.isNotBlank() }.forEach { b.add(JSONObject(it)) } }

    @Test fun readsWhatTheEngineWrites() {
        val rocks = book().rocks()
        assertEquals(sample.lines().count { it.isNotBlank() }, rocks.size)
        assertEquals("SIM-001", rocks.last().id) // newest first
        val first = rocks.last()
        assertEquals(Structure.BEDDING, first.structure); assertEquals("023/43 SE", first.reading?.azimuthText); assertEquals(true, first.reading?.trueNorth)
        assertNotNull(first.at)
        // This app's own geometry says the same as the engine.
        rocks.mapNotNull { it.reading }.forEach { r -> r.strike?.let { s ->
            val plane = RockPlane(s, r.dip)
            assertEquals(r.quadrantText, plane.quadrantText); assertEquals(r.dipDirection!!, plane.dipDirection, 1e-9)
        } }
    }

    @Test fun geometry() {
        val east = RockPlane(0.0, 30.0) // strikes north, dips east
        assertEquals("N-S / 30°E", east.quadrantText)
        assertEquals(RockLine(270.0, 60.0), east.pole)
        assertEquals(30.0, east.apparentDip(90.0), 1e-9); assertEquals(30.0, east.apparentDip(270.0), 1e-9); assertEquals(0.0, east.apparentDip(0.0), 1e-9)
        assertEquals(22.2, east.apparentDip(45.0), 0.05)
        // A fold with both limbs at 30°: the axis is horizontal and runs north-south.
        val west = RockPlane(180.0, 30.0)
        assertEquals(60.0, east.angleTo(west), 1e-6)
        east.meets(west)!!.let { assertEquals(0.0, it.plunge, 1e-6); assertEquals(0.0, it.trend % 180, 1e-6) }
        assertNull(east.meets(RockPlane(0.0, 30.0)))
        // The line where two planes meet is in both: each shows its plunge as apparent dip along it.
        val a = RockPlane(37.0, 62.0); val b = RockPlane(281.0, 48.0); val line = a.meets(b)!!
        assertEquals(line.plunge, a.apparentDip(line.trend), 1e-6); assertEquals(line.plunge, b.apparentDip(line.trend), 1e-6)
        assertEquals("N-S / 5°E", RockPlane(359.9, 5.0).quadrantText)
    }

    @Test fun editsOnlyWhatThePersonWroteAndDeletesWithThePhoto() {
        val book = book(sample.lines().take(3).joinToString("\n"))
        val before = book.rocks().first { it.id == "SIM-002" }
        assertTrue(book.edit("SIM-002", Structure.FAULT, true, " basalto ", " junto al río "))
        assertFalse(book.edit("NO", Structure.FAULT, true, "", ""))
        val after = book.rocks().first { it.id == "SIM-002" }
        assertEquals(Structure.FAULT, after.structure); assertTrue(after.overturned); assertEquals("basalto", after.name); assertEquals("junto al río", after.notes)
        assertEquals(before.reading!!.json.toString(), after.reading!!.json.toString()); assertEquals(before.at, after.at)
        book.photos.mkdirs()
        book.photo("a.jpg").writeText("a"); book.photo("suelta.jpg").writeText("b"); book.photo("ahora.jpg").writeText("c")
        book.add(JSONObject().put("id", "R-001").put("photos", JSONArray(listOf("a.jpg"))))
        book.sweep(but = "ahora.jpg")
        assertEquals(setOf("a.jpg", "ahora.jpg"), book.photos.list()!!.toSet())
        book.delete("R-001"); assertEquals(3, book.rocks().size); assertFalse(book.photo("a.jpg").exists())
    }

    /** A line cut halfway stays as it is, isn't shown and doesn't spoil the next; a photo's name can't leave its folder. */
    @Test fun survivesADamagedLog() {
        val folder = temp.newFolder()
        File(folder, "log.jsonl").writeText(sample.lines()[0] + "\n{\"id\":\"rota\",\"mea")
        val book = RockBook(folder)
        book.add(JSONObject().put("id", "G-001"))
        assertEquals(listOf("G-001", "SIM-001"), book.rocks().map { it.id })
        book.delete("G-001"); assertEquals(listOf("SIM-001"), book.rocks().map { it.id }); assertTrue("rota" in book.log())
        assertEquals(book.photos, book.photo("../../otra/x.jpg").parentFile)
        assertNull(Rock(JSONObject("{\"id\":\"x\",\"measurement\":{\"dip\":\"mal\"}}")).reading)
        assertEquals(emptyList<Rock>(), RockBook(temp.newFolder()).rocks())
    }

    @Test fun filtersByKind() {
        val all = book().log()
        assertEquals(all, RockBook.only(all, null))
        val joints = RockBook.only(all, Structure.JOINT).lines().filter { it.isNotBlank() }
        assertEquals(book().rocks().count { it.structure == Structure.JOINT }, joints.size); assertTrue(joints.isNotEmpty())
    }

    /** Two rocks with three named photos each, before it says what a photo looks like. */
    @Test fun learnsOnlyFromEnoughNamedPhotos() {
        fun photo(name: String) = Rock(JSONObject().put("id", "R").put("lithology", name).put("texture", JSONObject().put("features", JSONArray(listOf(1.0)))))
        val granite = List(3) { photo(" Granito") }
        assertNull(RockPhotos.lessons(granite)); assertNull(RockPhotos.lessons(granite + photo("pizarra") + photo("")))
        val ready = RockPhotos.lessons(granite + List(3) { photo("pizarra") } + photo("arena") + photo(""))!!
        assertEquals("[\"granito\",\"pizarra\"]", ready.getJSONArray("labels").toString()); assertEquals(6, ready.getJSONArray("examples").length())
        assertEquals(12.5, RockPhotos.millimetres(" 12,5 ")!!, 0.0)
        listOf("", "0", "1,2,3", "-4").forEach { assertNull(it, RockPhotos.millimetres(it)) }
    }

    /** The licences and privacy the app shows name the engine and its components, in both languages. */
    @Test fun theEngineIsCredited() {
        val assets = org.robolectric.RuntimeEnvironment.getApplication().assets
        for (l in listOf("es", "en")) {
            val shown = assets.open("familia/licenses_$l.md").bufferedReader().readText()
            for (name in listOf("geologia.aar", "jni-sys", "serde_json", "combine", "memchr", "WMM2025", "Permission is hereby granted")) assertTrue("$l $name", name in shown)
            assertTrue("CSV" in assets.open("familia/privacy_$l.md").bufferedReader().readText())
        }
    }
}
