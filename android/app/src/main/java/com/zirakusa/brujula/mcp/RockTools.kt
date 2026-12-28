package com.zirakusa.brujula.mcp

import com.zirakusa.brujula.data.Reading
import com.zirakusa.brujula.data.Rock
import com.zirakusa.brujula.data.RockLine
import com.zirakusa.brujula.data.RockPlane
import com.zirakusa.brujula.data.Secrets
import com.zirakusa.brujula.data.Structure
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import kotlin.math.roundToLong

/**
 * «Geología» for Arka: what the person measured and saved, read from the log. Measuring, writing and deleting are only done on
 * the phone, and the photos never leave. Where each was taken leaves only while the person shares the position.
 */
internal object RockTools {
    const val LIST = "compass_rocks"
    const val ONE = "compass_rock"
    private const val LIMIT = 50

    private fun prop(type: String, description: String) = JSONObject().put("type", type).put("description", description)

    val tools = listOf(
        CompassTools.Tool(LIST, "The geology log of Brújula, newest first: planes measured on rock with the phone (strike by the right-hand rule, " +
            "dip and dip direction in degrees; trend and plunge for a lineation), how good each is and its warnings, and photos of rocks with the name " +
            "the person gave them. north says whether the strike is from true or magnetic north. Where each was taken is null (location_hidden) until the " +
            "person allows the location (see compass_location). count is how many there are; only the newest «limit» are listed.",
            CompassTools.schema("structure" to prop("string", "Only this kind.").put("enum", JSONArray(Structure.entries.map { it.key })),
                "limit" to prop("integer", "How many, 1 to $LIMIT. Default 20.").put("minimum", 1).put("maximum", LIMIT))),
        CompassTools.Tool(ONE, "One record of the geology log, with the plane's pole. With «section» (a vertical cut's direction in degrees): the apparent dip on it. " +
            "With «with» (another record): the angle between both planes and the line where they meet (a fold's axis, a wedge). NOT_FOUND when there is " +
            "no such record; NO_PLANE when it has no strike (measured without north, a lineation or a photo).",
            CompassTools.schema("id" to prop("string", "The record's id, such as «G-004». Without it, the newest measurement."),
                "section" to prop("number", "Direction of the cut, 0 to 360."),
                "with" to prop("string", "Another record's id."))),
    )

    fun list(args: JSONObject, data: CompassData): JSONObject {
        val key = CompassTools.text(args, "structure")
        val only = key?.let { Structure.of(it) ?: throw ToolFailure("BAD_ARGUMENT", "«structure» must be one of: ${Structure.entries.joinToString { s -> s.key }}.") }
        val limit = if (!args.has("limit") || args.isNull("limit")) 20 else (args.opt("limit") as? Int)?.takeIf { it in 1..LIMIT }
            ?: throw ToolFailure("BAD_ARGUMENT", "«limit» must be a whole number from 1 to $LIMIT.")
        val found = data.rocks().filter { only == null || it.structure == only }
        return JSONObject().put("count", found.size).put("location_hidden", !data.sharesPlace).put("rocks", JSONArray(found.take(limit).map { rock(it, data.sharesPlace) }))
    }

    fun one(args: JSONObject, data: CompassData): JSONObject {
        val id = CompassTools.text(args, "id"); val with = CompassTools.text(args, "with")
        val section = if (!args.has("section") || args.isNull("section")) null else (args.opt("section") as? Number)?.toDouble()?.takeIf { it in 0.0..360.0 }
            ?: throw ToolFailure("BAD_ARGUMENT", "«section» must be a number from 0 to 360.")
        val all = data.rocks()
        fun find(q: String) = all.firstOrNull { it.id.equals(q, true) } ?: throw ToolFailure("NOT_FOUND", "No record «$q».")
        val rock = if (id != null) find(id) else all.firstOrNull { it.reading != null } ?: throw ToolFailure("NOT_FOUND", "There are no measurements yet.")
        val plane = plane(rock)
        if (plane == null && (section != null || with != null)) throw noPlane(rock)
        val out = rock(rock, data.sharesPlace).put("location_hidden", !data.sharesPlace).put("pole", plane?.pole?.let(::line) ?: JSONObject.NULL)
        if (plane != null && section != null) out.put("section", section).put("apparent_dip", round(plane.apparentDip(section)))
        if (plane != null && with != null) find(with).let { other ->
            val second = plane(other) ?: throw noPlane(other)
            out.put("with", other.id).put("angle_between", round(plane.angleTo(second))).put("intersection", plane.meets(second)?.let(::line) ?: JSONObject.NULL)
        }
        return out
    }

    private fun noPlane(rock: Rock) = ToolFailure("NO_PLANE", "The record ${rock.id} has no plane with strike.")
    /** On a lineation the phone's own plane means nothing. */
    private fun plane(rock: Rock) = rock.reading?.takeIf { rock.structure != Structure.LINEATION }?.let { r -> r.strike?.let { RockPlane(it, r.dip) } }
    private fun line(l: RockLine) = JSONObject().put("trend", round(l.trend)).put("plunge", round(l.plunge))

    private fun rock(r: Rock, shares: Boolean) = JSONObject().put("id", r.id).put("station", r.station.ifEmpty { null } ?: JSONObject.NULL)
        .put("time", Instant.ofEpochMilli(r.time).toString()).put("kind", if (r.reading != null) "measurement" else "photo")
        .put("structure", r.structure?.key ?: JSONObject.NULL).put("overturned", r.overturned)
        .put("rock_name", Secrets.mask(r.name)).put("notes", Secrets.mask(r.notes)).put("photos", r.photos.size)
        .put("latitude", r.at?.takeIf { shares }?.let { round(it.latitude, 6) } ?: JSONObject.NULL)
        .put("longitude", r.at?.takeIf { shares }?.let { round(it.longitude, 6) } ?: JSONObject.NULL)
        .also { out -> r.reading?.let { measured(out, r, it) } }

    private fun measured(out: JSONObject, rock: Rock, m: Reading) {
        val line = rock.structure == Structure.LINEATION
        fun put(key: String, value: Any?) = out.put(key, value ?: JSONObject.NULL)
        put("strike", m.strike?.takeIf { !line }?.let { round(it) }); put("dip", if (line) null else round(m.dip))
        put("dip_direction", m.dipDirection?.takeIf { !line }?.let { round(it) })
        put("notation", m.azimuthText.takeIf { !line }); put("quadrant", m.quadrantText.takeIf { !line })
        put("line", m.line?.takeIf { line }?.let(::line))
        put("north", when (m.trueNorth) { true -> "true"; false -> "magnetic"; null -> null })
        put("strike_error", m.strikeSigma?.takeIf { !line }?.let { round(it) }); put("dip_error", round(m.dipSigma))
        put("grade", m.grade); put("warnings", JSONArray(m.flags))
    }

    private fun round(value: Double, decimals: Int = 1): Double { val scale = Math.pow(10.0, decimals.toDouble()); return (value * scale).roundToLong() / scale }
}
