package com.zirakusa.brujula.mcp

import com.zirakusa.brujula.data.Ask
import com.zirakusa.brujula.data.Asked
import com.zirakusa.brujula.data.Secrets
import com.zirakusa.brujula.data.Alignment
import com.zirakusa.brujula.data.Barometer
import com.zirakusa.brujula.data.Deviation
import com.zirakusa.brujula.data.Directions
import com.zirakusa.brujula.data.Tilt
import com.zirakusa.brujula.data.TurnPhase
import com.zirakusa.brujula.data.TurnSource
import com.zirakusa.brujula.data.TurnState
import com.zirakusa.brujula.data.Dms
import com.zirakusa.brujula.data.Fix
import com.zirakusa.brujula.data.Geo
import com.zirakusa.brujula.data.Heading
import com.zirakusa.brujula.data.LatLon
import com.zirakusa.brujula.data.Leg
import com.zirakusa.brujula.data.NodeMap
import com.zirakusa.brujula.data.Places
import com.zirakusa.brujula.data.Place as Saved
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import kotlin.math.roundToLong

/** Where the phone is, as the tools see it. */
sealed interface Place {
    data object NoPermission : Place
    data object NoFix : Place
    data class At(val fix: Fix) : Place
}

/** What the tools read; the app gives the phone's sensors (see LiveCompass), tests a fake. Nothing here can change anything. */
interface CompassData {
    /** The person allowed Arka the position a moment ago ([com.zirakusa.brujula.data.LocationPass]). */
    val sharesPlace: Boolean
    /** Keeps what only the person can allow, for a tap inside the app. */
    fun ask(ask: Ask): Asked
    val hasCompass: Boolean
    /** A fresh heading, waiting a moment for the sensor if the screen is closed; null when none came in time. */
    suspend fun heading(): Heading?
    /** True while the magnetometer asks to be calibrated (accuracy low or unreliable). */
    val calibrating: Boolean
    fun place(): Place
    /** The places saved in «Mis lugares», in the order they were saved. */
    fun saved(): List<Saved> = emptyList()
    /** The heading locked with a touch on the dial (magnetic degrees), or null when it is free. */
    fun locked(): Float? = null
    /** The side «Alineación» is saying on the screen: 1 right, -1 left, 0 none (closed). */
    fun saidSide(): Int = 0
    /** Where «up» points in the screen's axes, waiting a moment for the sensor if the screen is closed. */
    suspend fun tilt(): Tilt? = null
    val hasBarometer: Boolean get() = false
    /** The phone has an accelerometer, all the level needs (no magnetometer). */
    val hasLevel: Boolean get() = false
    /** Air pressure in hPa, waiting a moment for the barometer if the screen is closed. */
    suspend fun pressure(): Float? = null
    /** «Giro» as it is now on the phone. */
    fun turn(): TurnState = TurnState()
    /** What this phone can measure a turn with. */
    val turnBy: TurnSource get() = TurnSource.NONE
    /** The geology log, newest first. */
    fun rocks(): List<com.zirakusa.brujula.data.Rock> = emptyList()
    fun now(): Long = System.currentTimeMillis()
}

/** An expected failure the AI can read (structuredContent.error.code), never a crash. */
class ToolFailure(val code: String, message: String) : Exception(message)

/**
 * The compass's MCP tools, all read-only. Where the phone is, and where the saved places are, leave only after the person says
 * yes inside Brújula ([PLACE]): the heading, the position, the saved points (a map of nodes) and the route
 * between them. Saving or removing a point is only done on the phone, with a touch. Arguments are checked one by one (an unknown
 * one is refused); nothing is ever run as code.
 */
object CompassTools {
    /** The only request there is: Arka may read the position for a while. */
    const val PLACE = "compass_location"
    fun still(ask: Ask) = ask.kind == PLACE && ask.args == "{}"

    class Tool(val name: String, val description: String, val schema: JSONObject)

    internal fun schema(vararg props: Pair<String, JSONObject>) = JSONObject()
        .put("type", "object").put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
        .put("required", JSONArray()).put("additionalProperties", false)

    val tools = listOf(
        Tool("compass_heading", "Where the phone points: degrees clockwise from magnetic north (and true north when the position " +
            "is known), the direction's name, the sensor's accuracy and whether it needs calibrating (figure-8).",
            schema("points" to JSONObject().put("type", "integer").put("enum", JSONArray(listOf(8, 16)))
                .put("description", "Direction names with 8 (Noroeste) or 16 (Nornoroeste) points. Default 8."))),
        Tool("compass_location", "The phone's latitude and longitude, decimal and in degrees-minutes-seconds, with the accuracy " +
            "in metres. The person must allow it inside Brújula first: needs_confirmation is true and nothing is shared until they tap " +
            "there; then ask again within ${com.zirakusa.brujula.data.LocationPass.MINUTES} minutes. Fails with NO_PERMISSION if the user has not allowed location, NO_FIX if there is no position yet.", schema()),
        Tool("compass_points", "The points saved in Brújula («Mis lugares»), in order: number, name, latitude and longitude " +
            "(decimal and degrees-minutes-seconds), where each sits on the node map (metres east and north of the group's centre) " +
            "and, when the phone's position is known, the distance and direction (from true north) from here. Coordinates and distances " +
            "from here are null (location_hidden) until the person allows the location (see compass_location).", schema()),
        Tool("compass_route", "Distance and direction (degrees from true north and its name) between saved points. Without " +
            "arguments: the whole route through every point in the order saved, leg by leg, with the total. With «to» only: " +
            "from where the phone is to that point (it tells the position, so the person allows it first, as in compass_location). With «from» and «to»: between two saved points. A point is its number (1, 2…) " +
            "or its name. NOT_FOUND when a point does not exist or there are fewer than two.",
            schema("from" to JSONObject().put("type", "string").put("description", "A saved point: its number or name."),
                "to" to JSONObject().put("type", "string").put("description", "A saved point: its number or name."))),
        Tool("compass_deviation", "The heading the user locked with a touch on the dial and how far the phone points from it " +
            "now: signed degrees (positive = turned right/clockwise of the lock), whole degrees and the side (left, right or " +
            "on_course within 2°). locked=false when nothing is locked. Locking is only done on the phone.", schema()),
        Tool("compass_level", "The phone's tilt from its sensors: pitch and roll in degrees, degrees from lying flat, whether it " +
            "is held upright and, if so, how far its edge is from horizontal, and whether it is level (within 1.5°). Also " +
            "«Alineación»: whether the phone is lying flat and, if a heading is locked, pointing at it (within 2°), and what is " +
            "missing: how far to turn and which way (the shorter one; near half a turn, the side the screen is saying) and which edge to raise and how much. The compass reads " +
            "best lying level.", schema()),
        Tool("compass_pressure", "Air pressure from the phone's barometer in hPa and the altitude estimated from it with the " +
            "standard barometric formula (sea level 1013.25 hPa; the weather can shift it by tens of metres). NO_SENSOR when " +
            "the phone has no barometer.", schema()),
        Tool("compass_turn", "«Giro», the turn counter for sport, as it is now on the phone: phase (idle, running, paused, done), " +
            "degrees turned since the start (signed, right positive, no limit) and the side, whole turns, the goal in degrees " +
            "(null when free) and its side, degrees left, whether it repeats, sets completed and which sensor measures it. It is " +
            "started, paused and finished only on the phone. An orientation aid, not a certified medical or sports instrument. " +
            "NO_SENSOR when the phone cannot measure turns.", schema()),
    ) + RockTools.tools

    suspend fun call(name: String, args: JSONObject, data: CompassData): JSONObject {
        val tool = tools.firstOrNull { it.name == name } ?: throw ToolFailure("UNKNOWN_TOOL", "No tool called «$name».")
        val allowed = tool.schema.getJSONObject("properties").keys().asSequence().toSet()
        args.keys().forEach { if (it !in allowed) throw ToolFailure("BAD_ARGUMENT", "Unknown argument «$it».") }
        return when (name) {
            "compass_heading" -> heading(points(args), data)
            "compass_points" -> points(data)
            "compass_route" -> route(text(args, "from"), text(args, "to"), data)
            "compass_deviation" -> deviation(data)
            "compass_level" -> level(data)
            "compass_pressure" -> pressure(data)
            "compass_turn" -> turn(data)
            RockTools.LIST -> RockTools.list(args, data)
            RockTools.ONE -> RockTools.one(args, data)
            else -> location(data)
        }
    }

    private fun points(args: JSONObject): Int {
        if (!args.has("points") || args.isNull("points")) return 8
        return (args.opt("points") as? Int)?.takeIf { it == 8 || it == 16 }
            ?: throw ToolFailure("BAD_ARGUMENT", "«points» must be 8 or 16.")
    }

    private suspend fun heading(points: Int, data: CompassData): JSONObject {
        if (!data.hasCompass) throw ToolFailure("NO_SENSOR", "This phone has no compass (magnetometer).")
        val h = data.heading() ?: throw ToolFailure("NO_READING", "The compass gave no reading. Try again in a moment.")
        return JSONObject().put("degrees", round(h.degrees.toDouble(), 1)).put("reference", "magnetic north")
            .put("true_degrees", h.trueDegrees?.let { round(it.toDouble(), 1) } ?: JSONObject.NULL)
            .put("declination", h.declination?.let { round(it.toDouble(), 1) } ?: JSONObject.NULL)
            .put("direction", Directions.spanish(h.degrees, points)).put("direction_short", Directions.short(h.degrees, points))
            .put("points", points).put("accuracy", h.accuracy.key).put("calibrating", data.calibrating)
    }

    private suspend fun deviation(data: CompassData): JSONObject {
        if (!data.hasCompass) throw ToolFailure("NO_SENSOR", "This phone has no compass (magnetometer).")
        val lock = data.locked() ?: return JSONObject().put("locked", false).put("locked_degrees", JSONObject.NULL)
            .put("deviation_degrees", JSONObject.NULL).put("side", JSONObject.NULL)
            .put("hint", "Nothing is locked: the user taps the dial on the phone to lock the heading.")
        val h = data.heading() ?: throw ToolFailure("NO_READING", "The compass gave no reading. Try again in a moment.")
        val d = Deviation.of(lock, h.degrees)
        return JSONObject().put("locked", true).put("reference", "magnetic north")
            .put("locked_degrees", round(lock.toDouble(), 1))
            .put("locked_true_degrees", h.declination?.let { round(com.zirakusa.brujula.data.Angles.wrap(lock + it).toDouble(), 1) } ?: JSONObject.NULL)
            .put("locked_direction", Directions.spanish(lock, 16))
            .put("current_degrees", round(h.degrees.toDouble(), 1))
            .put("deviation_degrees", round(d.degrees.toDouble(), 1)).put("deviation_whole", d.whole).put("side", d.side.key)
    }

    private suspend fun level(data: CompassData): JSONObject {
        if (!data.hasLevel) throw ToolFailure("NO_SENSOR", "This phone has no accelerometer, which the level needs.")
        val t = data.tilt() ?: throw ToolFailure("NO_READING", "The sensors gave no reading. Try again in a moment.")
        val lock = data.locked()
        // Without a heading it still says the level; being on the locked heading is then unknown, so not aligned.
        val turn = lock?.let { l -> if (data.hasCompass) data.heading()?.let { Alignment.sided(Alignment.turn(it.degrees, l), data.saidSide()) } else null }
        val flat = t.fromFlat <= Alignment.FLAT
        val turned = lock == null || turn != null && kotlin.math.abs(turn) <= Alignment.TURN
        val (edge, by) = Alignment.lowEdge(t)
        val held = t.fromFlat > Alignment.HELD
        val missing = JSONArray().apply {
            if (!turned) put(if (turn == null) "heading_unavailable" else "turn")
            if (!flat) put(if (held) "lay_flat" else "raise_edge")
        }
        return JSONObject().put("pitch", round(t.pitch.toDouble(), 1)).put("roll", round(t.roll.toDouble(), 1))
            .put("from_flat", round(t.fromFlat.toDouble(), 1)).put("upright", t.upright)
            .put("edge", if (t.upright) round(t.edge.toDouble(), 1) else JSONObject.NULL)
            .put("level", t.level).put("tolerance", Tilt.LEVEL.toDouble())
            .put("aligned", flat && turned).put("heading_locked", lock != null).put("missing", missing)
            .put("turn_degrees", turn?.let { round(it.toDouble(), 1) } ?: JSONObject.NULL)
            .put("turn_side", turn?.let { if (turned) "on_course" else if (it > 0) "right" else "left" } ?: JSONObject.NULL)
            .put("raise_edge", if (flat || held) JSONObject.NULL else edge.key)
            .put("raise_degrees", if (flat || held) JSONObject.NULL else round(by.toDouble(), 1))
    }

    private fun turn(data: CompassData): JSONObject {
        val t = data.turn()
        if (data.turnBy == TurnSource.NONE && t.phase == TurnPhase.IDLE) throw ToolFailure("NO_SENSOR", "This phone has no sensor to measure turns.")
        val idle = t.phase == TurnPhase.IDLE
        return JSONObject().put("phase", t.phase.key).put("active", t.active)
            .put("degrees", round(t.degrees, 1)).put("side", when { t.degrees >= 0.5 -> "right"; t.degrees <= -0.5 -> "left"; else -> "none" })
            .put("turns", t.turns)
            .put("goal_degrees", t.goal ?: JSONObject.NULL)
            .put("goal_side", if (t.goal == null) JSONObject.NULL else if (t.side < 0) "left" else "right")
            .put("remaining_degrees", t.remaining?.let { round(it, 1) } ?: JSONObject.NULL)
            .put("repeat", t.repeat).put("sets", t.sets)
            .put("source", (if (idle) data.turnBy else t.source).key)
            .put("affected_by_metal", (if (idle) data.turnBy else t.source) == TurnSource.COMPASS)
            .put("hint", if (idle) "No turn under way: the user starts one on the phone, in «Giro»." else JSONObject.NULL)
            .put("note", "An orientation aid, not a certified medical or sports instrument.")
    }

    private suspend fun pressure(data: CompassData): JSONObject {
        if (!data.hasBarometer) throw ToolFailure("NO_SENSOR", "This phone has no barometer (pressure sensor).")
        val hpa = data.pressure() ?: throw ToolFailure("NO_READING", "The barometer gave no reading. Try again in a moment.")
        return JSONObject().put("pressure_hpa", round(hpa.toDouble(), 1))
            .put("altitude_m", round(Barometer.altitude(hpa).toDouble(), 1))
            .put("sea_level_hpa", Barometer.SEA_LEVEL_HPA.toDouble())
            .put("method", "standard barometric formula (International Standard Atmosphere)")
            .put("note", "Estimated: the real sea-level pressure changes with the weather, so the altitude can be off by tens of metres.")
    }

    internal fun text(args: JSONObject, key: String): String? {
        if (!args.has(key) || args.isNull(key)) return null
        return (args.opt(key) as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= 60 }
            ?: throw ToolFailure("BAD_ARGUMENT", "«$key» must be text of 1 to 60 characters.")
    }

    /** Names the person wrote leave without their keys, and are looked for as they leave: guessing one says nothing. */
    private fun named(data: CompassData) = data.saved().map { it.copy(name = Secrets.mask(it.name)) }

    /** Asks the person, once, for the position. */
    private fun askPlace(data: CompassData): JSONObject = when (data.ask(Ask(PLACE))) {
        Asked.WAITING -> JSONObject().put("needs_confirmation", true).put("done", false)
            .put("message", "Nothing was shared. The person has to allow the location inside Brújula; after that, ask again.")
        Asked.TOO_MANY -> throw ToolFailure("TOO_MANY", "Too many requests: the person has to answer the ones waiting in Brújula first.")
        Asked.SILENT -> throw ToolFailure("NOTIFICATIONS_OFF", "Brújula's notifications are off, so it can't ask the person. Nothing was shared.")
    }

    private fun points(data: CompassData): JSONObject {
        val saved = named(data)
        val shares = data.sharesPlace
        val at = (data.place() as? Place.At)?.fix?.at
        val from = at.takeIf { shares }
        val map = NodeMap.of(saved)
        val list = JSONArray()
        saved.forEachIndexed { i, p ->
            val node = map.nodes[i]
            list.put(JSONObject().put("number", i + 1).put("name", p.name)
                .put("latitude", if (shares) round(p.at.latitude, 6) else JSONObject.NULL).put("longitude", if (shares) round(p.at.longitude, 6) else JSONObject.NULL)
                .put("latitude_dms", if (shares) Dms.format(p.at.latitude) + (if (Dms.isNorth(p.at.latitude)) " N" else " S") else JSONObject.NULL)
                .put("longitude_dms", if (shares) Dms.format(p.at.longitude) + (if (Dms.isEast(p.at.longitude)) " E" else " W") else JSONObject.NULL)
                .put("east_m", round(node.x, 1)).put("north_m", round(node.y, 1))
                .put("distance_m", from?.let { round(Geo.distance(it, p.at), 1) } ?: JSONObject.NULL)
                .put("bearing", from?.let { round(Geo.bearing(it, p.at).toDouble(), 1) } ?: JSONObject.NULL)
                .put("direction", from?.let { Directions.spanish(Geo.bearing(it, p.at), 16) } ?: JSONObject.NULL))
        }
        return JSONObject().put("count", saved.size).put("max", Places.MAX).put("position_known", at != null).put("location_hidden", !shares).put("points", list)
    }

    private fun route(fromName: String?, toName: String?, data: CompassData): JSONObject {
        val saved = named(data)
        fun find(q: String) = NodeMap.find(saved, q)?.let { saved[it] } ?: throw ToolFailure("NOT_FOUND", "No saved point «$q».")
        val legs: List<Leg> = when {
            fromName != null && toName == null -> throw ToolFailure("BAD_ARGUMENT", "Give «to» too (or only «to» to start from here).")
            fromName != null -> listOf(NodeMap.leg(find(fromName), find(toName!!)))
            toName != null -> {
                val to = find(toName)
                val at = when (val p = data.place()) {
                    Place.NoPermission -> throw ToolFailure("NO_PERMISSION", "The user has not allowed location for Brújula.")
                    Place.NoFix -> throw ToolFailure("NO_FIX", "No position yet (no GPS or network fix). Try again outdoors in a moment.")
                    is Place.At -> if (data.sharesPlace) p.fix.at else return askPlace(data)
                }
                listOf(NodeMap.leg(Saved(NodeMap.HERE, at), to))
            }
            saved.size < 2 -> throw ToolFailure("NOT_FOUND", "A route needs at least two saved points (there are ${saved.size}).")
            else -> NodeMap.route(saved)
        }
        val total = legs.sumOf { it.metres }
        return JSONObject().put("reference", "true north").put("total_m", round(total, 1)).put("total", Geo.formatDistance(total))
            .put("legs", JSONArray(legs.map { l ->
                JSONObject().put("from", l.from).put("to", l.to).put("distance_m", round(l.metres, 1)).put("distance", Geo.formatDistance(l.metres))
                    .put("bearing", round(l.bearing.toDouble(), 1)).put("direction", Directions.spanish(l.bearing, 16))
            }))
    }

    private fun location(data: CompassData): JSONObject = when (val p = data.place()) {
        Place.NoPermission -> throw ToolFailure("NO_PERMISSION", "The user has not allowed location for Brújula.")
        Place.NoFix -> throw ToolFailure("NO_FIX", "No position yet (no GPS or network fix). Try again outdoors in a moment.")
        is Place.At -> if (!data.sharesPlace) askPlace(data) else {
            val f = p.fix
            JSONObject().put("latitude", round(f.latitude, 6)).put("longitude", round(f.longitude, 6))
                .put("latitude_dms", Dms.format(f.latitude) + if (Dms.isNorth(f.latitude)) " N" else " S")
                .put("longitude_dms", Dms.format(f.longitude) + if (Dms.isEast(f.longitude)) " E" else " W")
                .put("accuracy_m", f.accuracyM?.let { round(it.toDouble(), 1) } ?: JSONObject.NULL)
                .put("time", if (f.time > 0) Instant.ofEpochMilli(f.time).toString() else JSONObject.NULL)
                .put("age_seconds", if (f.time > 0) ((data.now() - f.time) / 1000).coerceAtLeast(0) else JSONObject.NULL)
        }
    }

    private fun round(value: Double, decimals: Int): Double {
        val scale = Math.pow(10.0, decimals.toDouble())
        return (value * scale).roundToLong() / scale
    }
}
