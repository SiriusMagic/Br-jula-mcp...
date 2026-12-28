package com.zirakusa.brujula.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What was measured; [key] is the engine's word for it, in the file and by MCP. */
enum class Structure(val key: String) {
    BEDDING("bedding"), FOLIATION("foliation"), JOINT("joint"), FAULT("fault"), VEIN("vein"), CONTACT("contact"), LINEATION("lineation"), OTHER("other");
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

/** One measurement as the engine gives it. [strike] is null without north: only the dip counts then. */
class Reading(val json: JSONObject) {
    val dip = json.getDouble("dip")
    val strike = json.optJSONObject("plane")?.number("strike")
    val dipDirection = json.number("dip_direction")
    val line = json.optJSONObject("line")?.let { RockLine(it.getDouble("trend"), it.getDouble("plunge")) }
    val azimuthText = json.text("azimuth_text")
    val quadrantText = json.text("quadrant_text")
    val strikeSigma = json.number("strike_sigma")
    val dipSigma = json.number("dip_sigma") ?: 0.0
    /** good, fair, poor. */
    val grade = json.text("grade") ?: "poor"
    /** moved, magnetic_disturbance, north_carried… */
    val flags = json.optJSONArray("flags").texts()
    /** From true north; false: magnetic (there was no position); null: there was no north. */
    val trueNorth = if (strike == null) null else json.number("declination") != null
}

/** A line of the log: a measurement or a photo, with where and when. */
class Rock(val json: JSONObject) {
    val id = json.optString("id")
    val station = json.text("station").orEmpty()
    val time = json.optLong("unix_ms")
    val structure = Structure.of(json.text("structure"))
    val overturned = json.optBoolean("overturned")
    val name = json.text("lithology").orEmpty()
    val notes = json.text("notes").orEmpty()
    val photos = json.optJSONArray("photos").texts()
    val at = json.number("lat")?.let { lat -> json.number("lon")?.let { LatLon(lat, it) } }
    val reading = json.optJSONObject("measurement")?.let { runCatching { Reading(it) }.getOrNull() }
    val texture = json.optJSONObject("texture")
}

private fun JSONObject.text(key: String) = if (isNull(key)) null else optString(key)
private fun JSONObject.number(key: String) = if (isNull(key)) null else optDouble(key).takeIf { it.isFinite() }
private fun JSONArray?.texts() = this?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()

/**
 * The geology log, only on this phone: a line of JSON for each measurement or photo ([file]), so being cut off halfway can
 * only lose the last, and the photos next to it. A line that can't be read is kept as it is and not shown.
 */
class RockBook(folder: File) {
    private val file = File(folder, "log.jsonl")
    val photos = File(folder, "photos")

    fun log(): String = synchronized(LOCK) { if (file.exists()) file.readText() else "" }
    /** Newest first. */
    fun rocks(): List<Rock> = log().lineSequence().mapNotNull(::read).toList().asReversed()

    fun add(record: JSONObject) = synchronized(LOCK) {
        file.parentFile?.mkdirs()
        val old = log()
        file.appendText((if (old.isEmpty() || old.endsWith("\n")) "" else "\n") + record + "\n")
    }

    /** Only what the person wrote changes: the measurement stays as it was taken. False if it is no longer there. */
    fun edit(id: String, structure: Structure?, overturned: Boolean, name: String, notes: String): Boolean {
        var found = false
        rewrite { line ->
            val rock = read(line)
            if (rock?.id != id) line else { found = true
                rock.json.put("structure", structure?.key ?: JSONObject.NULL).put("overturned", overturned).put("lithology", name.trim()).put("notes", notes.trim()).toString() }
        }
        return found
    }

    /** With its photos. */
    fun delete(id: String) {
        val gone = rocks().filter { it.id == id }
        rewrite { line -> line.takeIf { read(it)?.id != id } }
        gone.flatMap { it.photos }.forEach { photo(it).delete() }
    }

    fun photo(name: String) = File(photos, File(name).name)
    /** Photos taken and never saved go, except [but], the one on the screen. */
    fun sweep(but: String?) {
        val used = rocks().flatMap { it.photos }.toSet()
        photos.listFiles()?.forEach { if (it.name !in used && it.name != but) it.delete() }
    }

    private fun read(line: String) = if (line.isBlank()) null else runCatching { Rock(JSONObject(line)) }.getOrNull()?.takeIf { it.id.isNotEmpty() }
    private fun rewrite(change: (String) -> String?) = synchronized(LOCK) {
        if (!file.exists()) return@synchronized
        val next = File(file.path + ".new")
        next.writeText(log().lineSequence().filter { it.isNotBlank() }.mapNotNull(change).joinToString("") { it + "\n" })
        if (!next.renameTo(file)) { file.writeText(next.readText()); next.delete() }
    }

    companion object {
        const val FOLDER = "geology"
        /** The screen and Arka's tools may read at once. */
        private val LOCK = Any()
        /** The lines of [log] that are about [structure]; all of them when null. */
        fun only(log: String, structure: Structure?) = if (structure == null) log
            else log.lineSequence().filter { l -> runCatching { JSONObject(l).optString("structure") == structure.key }.getOrDefault(false) }.joinToString("") { it + "\n" }
    }
}
