package com.zirakusa.brujula

import com.zirakusa.brujula.data.Accuracy
import com.zirakusa.brujula.data.Fix
import com.zirakusa.brujula.data.Heading
import com.zirakusa.brujula.mcp.Access
import com.zirakusa.brujula.mcp.CompassData
import com.zirakusa.brujula.mcp.McpHandler
import com.zirakusa.brujula.mcp.Place
import com.zirakusa.brujula.mcp.Token
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The compass's MCP: tools list, good calls, bad arguments, unknown tool and not found, no permission or fix, tokens, hub link. */
@RunWith(RobolectricTestRunner::class)
class McpTest {
    /** A fake compass: the tests set what the sensors would say. */
    private class Fake : CompassData {
        override var hasCompass = true
        var reading: Heading? = Heading(288.04f, Accuracy.HIGH, declination = -3.5f)
        override var calibrating = false
        var where: Place = Place.At(Fix(-3.606389, -79.085278, 12.5f, 1_763_000_000_000))
        var points = listOf(com.zirakusa.brujula.data.Place("Coche", com.zirakusa.brujula.data.LatLon(-3.6054, -79.0853)),
            com.zirakusa.brujula.data.Place("Mirador", com.zirakusa.brujula.data.LatLon(-3.6054, -79.0843)))
        override fun saved() = points
        var lock: Float? = 280f
        override fun locked() = lock
        var level: com.zirakusa.brujula.data.Tilt? = com.zirakusa.brujula.data.Tilt(0f, 0f, 1f)
        override suspend fun tilt() = level
        override var hasBarometer = true
        override var hasLevel = true
        var hpa: Float? = 1000f
        override suspend fun pressure() = hpa
        override suspend fun heading() = reading
        override fun place() = where
        override fun now() = 1_763_000_042_000
    }

    private val data = Fake()
    private val reader = Token("bru_" + "r".repeat(40), Access.READ)
    private val handler = McpHandler({ listOf(reader) }, data, "0.1.0")

    private fun rpc(token: Token, method: String, params: JSONObject = JSONObject()) = runBlocking {
        JSONObject(handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer ${token.secret}"), emptyMap(),
            JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params).toString()).body)
    }
    private fun tool(name: String, args: JSONObject) =
        rpc(reader, "tools/call", JSONObject().put("name", name).put("arguments", args)).getJSONObject("result")
    private fun ok(name: String, args: JSONObject = JSONObject()) =
        tool(name, args).also { assertFalse(it.toString(), it.optBoolean("isError")) }.getJSONObject("structuredContent")
    private fun code(name: String, args: JSONObject = JSONObject()) = tool(name, args).also { assertTrue(it.optBoolean("isError")) }
        .getJSONObject("structuredContent").getJSONObject("error").getString("code")

    @Test fun toolsListIsReadOnly() {
        val tools = rpc(reader, "tools/list").getJSONObject("result").getJSONArray("tools")
        assertEquals(listOf("compass_heading", "compass_location", "compass_points", "compass_route", "compass_deviation",
            "compass_level", "compass_pressure"), (0 until tools.length()).map { tools.getJSONObject(it).getString("name") })
        (0 until tools.length()).forEach { assertTrue(tools.getJSONObject(it).getJSONObject("annotations").getBoolean("readOnlyHint")) }
        val init = rpc(reader, "initialize").getJSONObject("result")
        assertEquals("brujula", init.getJSONObject("serverInfo").getString("name"))
        assertEquals("0.1.0", init.getJSONObject("serverInfo").getString("version"))
        val meta = init.getJSONObject("_meta").getJSONObject(McpHandler.TOKEN_META)
        assertEquals("redirect", meta.getString("kind")); assertEquals("read", meta.getString("mode"))
    }

    @Test fun headingAndLocation() {
        val h = ok("compass_heading")
        assertEquals(288.0, h.getDouble("degrees"), 1e-9)
        assertEquals(284.5, h.getDouble("true_degrees"), 1e-9)
        assertEquals("Oeste", h.getString("direction")); assertEquals("W", h.getString("direction_short"))
        assertEquals("high", h.getString("accuracy")); assertFalse(h.getBoolean("calibrating"))
        val h16 = ok("compass_heading", JSONObject().put("points", 16))
        assertEquals("Oestenoroeste", h16.getString("direction")); assertEquals(16, h16.getInt("points"))
        data.reading = Heading(10f, Accuracy.LOW); data.calibrating = true
        val low = ok("compass_heading")
        assertEquals("low", low.getString("accuracy")); assertTrue(low.getBoolean("calibrating")); assertTrue(low.isNull("true_degrees"))

        val p = ok("compass_location")
        assertEquals(-3.606389, p.getDouble("latitude"), 1e-9); assertEquals(-79.085278, p.getDouble("longitude"), 1e-9)
        assertEquals("3°36′23″ S", p.getString("latitude_dms")); assertEquals("79°05′07″ W", p.getString("longitude_dms"))
        assertEquals(12.5, p.getDouble("accuracy_m"), 1e-9); assertEquals(42, p.getInt("age_seconds"))
    }

    /** «Mis lugares» as nodes, and the route: whole, from here, or between two points (by number or name). */
    @Test fun pointsAndRoute() {
        val p = ok("compass_points")
        assertEquals(2, p.getInt("count")); assertTrue(p.getBoolean("position_known"))
        val coche = p.getJSONArray("points").getJSONObject(0)
        assertEquals("Coche", coche.getString("name")); assertEquals(1, coche.getInt("number"))
        assertEquals("3°36′19″ S", coche.getString("latitude_dms"))
        assertEquals(110.0, coche.getDouble("distance_m"), 1.0); assertEquals("Norte", coche.getString("direction"))
        assertEquals(-55.5, coche.getDouble("east_m"), 0.5); assertEquals(0.0, coche.getDouble("north_m"), 0.1)

        val all = ok("compass_route")
        assertEquals(1, all.getJSONArray("legs").length())
        val leg = all.getJSONArray("legs").getJSONObject(0)
        assertEquals("Coche", leg.getString("from")); assertEquals("Mirador", leg.getString("to"))
        assertEquals(111.0, leg.getDouble("distance_m"), 1.0); assertEquals(90.0, leg.getDouble("bearing"), 0.5)
        assertEquals("Este", leg.getString("direction")); assertEquals("true north", all.getString("reference"))

        val fromHere = ok("compass_route", JSONObject().put("to", "mirador")).getJSONArray("legs").getJSONObject(0)
        assertEquals("Tú", fromHere.getString("from")); assertEquals("Mirador", fromHere.getString("to"))
        val between = ok("compass_route", JSONObject().put("from", "2").put("to", "1")).getJSONArray("legs").getJSONObject(0)
        assertEquals(270.0, between.getDouble("bearing"), 0.5)

        data.where = Place.NoFix
        assertFalse(ok("compass_points").getBoolean("position_known"))
        assertTrue(ok("compass_points").getJSONArray("points").getJSONObject(0).isNull("distance_m"))
        assertEquals("NO_FIX", code("compass_route", JSONObject().put("to", "Coche")))
    }

    @Test fun pointsNotFound() {
        assertEquals("NOT_FOUND", code("compass_route", JSONObject().put("to", "Playa")))
        assertEquals("NOT_FOUND", code("compass_route", JSONObject().put("from", "Coche").put("to", "7")))
        data.points = data.points.take(1)
        assertEquals("NOT_FOUND", code("compass_route"))
        data.points = emptyList()
        assertEquals(0, ok("compass_points").getInt("count"))
    }

    /** The heading locked on the dial and how far the phone is from it (crossing north the short way). */
    @Test fun deviationFromTheLock() {
        val d = ok("compass_deviation")
        assertTrue(d.getBoolean("locked")); assertEquals(280.0, d.getDouble("locked_degrees"), 1e-9)
        assertEquals(8.0, d.getDouble("deviation_degrees"), 0.05); assertEquals("right", d.getString("side"))
        assertEquals(276.5, d.getDouble("locked_true_degrees"), 1e-9); assertEquals(288.0, d.getDouble("current_degrees"), 1e-9)
        data.lock = 10f; data.reading = Heading(355f, Accuracy.HIGH)
        val left = ok("compass_deviation")
        assertEquals(-15.0, left.getDouble("deviation_degrees"), 1e-9); assertEquals(15, left.getInt("deviation_whole"))
        assertEquals("left", left.getString("side"))
        data.reading = Heading(11f, Accuracy.HIGH)
        assertEquals("on_course", ok("compass_deviation").getString("side"))
        data.lock = null
        val free = ok("compass_deviation")
        assertFalse(free.getBoolean("locked")); assertTrue(free.isNull("deviation_degrees"))
    }

    @Test fun levelAndPressure() {
        val flat = ok("compass_level")
        assertTrue(flat.getBoolean("level")); assertFalse(flat.getBoolean("upright")); assertEquals(0.0, flat.getDouble("from_flat"), 1e-9)
        assertTrue(flat.isNull("edge"))
        data.level = com.zirakusa.brujula.data.Tilt(0.1f, 1f, 0f)
        val up = ok("compass_level")
        assertTrue(up.getBoolean("upright")); assertEquals(5.7, up.getDouble("edge"), 0.05); assertFalse(up.getBoolean("level"))

        val p = ok("compass_pressure")
        assertEquals(1000.0, p.getDouble("pressure_hpa"), 1e-9); assertEquals(110.9, p.getDouble("altitude_m"), 0.05)
        assertEquals(1013.25, p.getDouble("sea_level_hpa"), 1e-9)
        assertEquals("BAD_ARGUMENT", code("compass_pressure", JSONObject().put("sea_level", 1020)))
        assertEquals("BAD_ARGUMENT", code("compass_level", JSONObject().put("axis", "x")))
        assertEquals("BAD_ARGUMENT", code("compass_deviation", JSONObject().put("lock", 90)))
    }

    /** No barometer, no reading yet or no compass: an error the AI can read, never a made-up value. */
    @Test fun missingSensorsAreSaid() {
        data.hpa = null
        assertEquals("NO_READING", code("compass_pressure"))
        data.hasBarometer = false
        assertEquals("NO_SENSOR", code("compass_pressure"))
        data.level = null
        assertEquals("NO_READING", code("compass_level"))
        data.reading = null
        assertEquals("NO_READING", code("compass_deviation"))
        data.hasCompass = false
        assertEquals("NO_SENSOR", code("compass_deviation"))
        assertEquals("NO_READING", code("compass_level"))                                  // no magnetometer: the level still asks the sensor
    }

    /** The level needs only the accelerometer: it answers on a phone without a magnetometer, and says so when there is none. */
    @Test fun levelWithoutMagnetometer() {
        data.hasCompass = false
        assertEquals("NO_SENSOR", code("compass_heading"))
        assertTrue(ok("compass_level").getBoolean("level"))
        data.hasLevel = false
        val t = tool("compass_level", JSONObject())
        assertTrue(t.optBoolean("isError"))
        val err = t.getJSONObject("structuredContent").getJSONObject("error")
        assertEquals("NO_SENSOR", err.getString("code")); assertTrue(err.getString("message").contains("accelerometer"))
    }

    @Test fun badArgumentsAreRefused() {
        assertEquals("BAD_ARGUMENT", code("compass_route", JSONObject().put("from", "Coche")))
        assertEquals("BAD_ARGUMENT", code("compass_route", JSONObject().put("to", 1)))
        assertEquals("BAD_ARGUMENT", code("compass_route", JSONObject().put("to", " ")))
        assertEquals("BAD_ARGUMENT", code("compass_points", JSONObject().put("near", true)))
        assertEquals("BAD_ARGUMENT", code("compass_heading", JSONObject().put("units", "rad")))
        assertEquals("BAD_ARGUMENT", code("compass_heading", JSONObject().put("points", 12)))
        assertEquals("BAD_ARGUMENT", code("compass_heading", JSONObject().put("points", "16")))
        assertEquals("BAD_ARGUMENT", code("compass_location", JSONObject().put("precise", true)))
    }

    @Test fun unknownToolAndNotFound() = runBlocking {
        assertEquals("UNKNOWN_TOOL", code("compass_set_north", JSONObject()))
        assertEquals(-32601, rpc(reader, "compass/eval").getJSONObject("error").getInt("code"))
        assertEquals(404, handler.handle("POST", "/other", emptyMap(), emptyMap(), "{}").status)
        data.where = Place.NoPermission
        assertEquals("NO_PERMISSION", code("compass_location"))
        data.where = Place.NoFix
        assertEquals("NO_FIX", code("compass_location"))
        data.reading = null
        assertEquals("NO_READING", code("compass_heading"))
        data.hasCompass = false
        assertEquals("NO_SENSOR", code("compass_heading"))
    }

    @Test fun wrongAndPausedTokensAreRefused() = runBlocking {
        val body = """{"jsonrpc":"2.0","id":1,"method":"tools/list"}"""
        assertEquals(200, handler.handle("POST", "/mcp", mapOf("X-Api-Key" to reader.secret), emptyMap(), body).status)
        assertEquals(200, handler.handle("POST", "/mcp", emptyMap(), mapOf("token" to reader.secret), body).status)
        assertEquals(401, handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer wrong_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"), emptyMap(), body).status)
        assertEquals(401, handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer wrong_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"), emptyMap(), body).status)
        assertEquals(401, handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer bru_wrong"), emptyMap(), body).status)
        assertEquals(401, handler.handle("POST", "/mcp", emptyMap(), emptyMap(), body).status)
        assertTrue(Token.secret().startsWith("bru_"))
    }

    /** Arka runs the tools through the signed IPC door (`familia` › hub): only Arka, only with the switch on, no public link. */
    @Test fun arkaRunsToolsOverIpc() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        com.zirakusa.brujula.mcp.McpMode.load(app)
        val list = JSONObject(com.zirakusa.brujula.mcp.McpMode.local("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")!!)
        assertTrue(list.getJSONObject("result").getJSONArray("tools").length() > 0)
        com.zirakusa.familia.hub.HubIpc.load(app)
        fun ask(method: String, arka: Boolean = true) = com.zirakusa.familia.hub.HubIpc.answer(method,
            android.os.Bundle().apply { putString("request", """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""") }, arka, "com.zirakusa.gatewayhub", run = { com.zirakusa.brujula.mcp.McpMode.local(it) })
        com.zirakusa.familia.hub.HubIpc.enable(false)
        assertEquals("NOT_SAME_DEVELOPER", ask("tool", arka = false).getString("error"))
        assertEquals("IPC_OFF", ask("tool").getString("error"))
        com.zirakusa.familia.hub.HubIpc.enable(true)
        assertEquals(2, JSONObject(ask("tool").getString("response")!!).getInt("id"))
        assertEquals("IPC_ONLY", ask("link").getString("error"))
        com.zirakusa.familia.hub.HubIpc.enable(false)
    }
}
