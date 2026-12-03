package com.zirakusa.brujula

import com.zirakusa.brujula.data.LatLon
import com.zirakusa.brujula.data.NodeMap
import com.zirakusa.brujula.data.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The node map of saved places: projection, route legs, scale and finding a point by number or name. */
class NodesTest {
    // About 111 m north and 111 m east of the first point, near the equator (Quito).
    private val casa = Place("Casa", LatLon(-0.2000, -78.5000))
    private val coche = Place("Coche", LatLon(-0.1990, -78.5000))
    private val cafe = Place("Café", LatLon(-0.1990, -78.4990))

    @Test fun nodesSitEastAndNorthOfTheCentre() {
        val map = NodeMap.of(listOf(casa, coche, cafe))
        assertEquals(listOf(1, 2, 3), map.nodes.map { it.number })
        val (a, b, c) = map.nodes
        assertEquals(111.2, b.y - a.y, 0.5)                 // Coche is north of Casa
        assertEquals(0.0, b.x - a.x, 0.01)
        assertEquals(111.2, c.x - b.x, 0.5)                 // Café is east of Coche
        assertEquals(0.0, map.nodes.sumOf { it.x }, 1e-6)  // centred
        assertEquals(2, map.legs.size)
        assertEquals(0f, map.legs[0].bearing, 0.5f); assertEquals(90f, map.legs[1].bearing, 0.5f)
        assertEquals(222.4, map.total, 1.0)
    }

    @Test fun hereIsNodeZeroAndNotPartOfTheRoute() {
        val map = NodeMap.of(listOf(casa), LatLon(-0.2010, -78.5000))
        assertEquals(listOf(1, 0), map.nodes.map { it.number })
        assertTrue(map.legs.isEmpty()); assertEquals(0.0, map.total, 0.0)
        assertEquals(55.6, map.span, 0.1)                    // 111 m apart: half of it each side
        assertEquals(NodeMap.MIN_SPAN, NodeMap.of(listOf(casa)).span, 0.0)   // one point: the smallest map
        assertTrue(NodeMap.of(emptyList()).nodes.isEmpty())
    }

    @Test fun pixelsKeepNorthUpAndTheScaleBarIsRound() {
        val map = NodeMap.of(listOf(casa, coche))
        val (x1, y1) = map.pixel(map.nodes[0], 400f, 20f); val (x2, y2) = map.pixel(map.nodes[1], 400f, 20f)
        assertEquals(x1, x2, 0.01f); assertTrue(y2 < y1)
        assertEquals(20f, y2, 0.5f); assertEquals(380f, y1, 0.5f)
        assertEquals(20.0, map.scaleBar, 0.0)               // span 55.6 m → half 27.8 → 20 m
        assertEquals(200.0, NodeMap.of(listOf(casa, Place("Lejos", LatLon(-0.2, -78.49)))).scaleBar, 0.0)   // 1,1 km: half 556 → 200 m
    }

    @Test fun findsByNumberOrNameIgnoringAccents() {
        val places = listOf(casa, coche, cafe, Place("Casa de Ana", LatLon(0.0, 0.0)))
        assertEquals(2, NodeMap.find(places, "3"))
        assertEquals(2, NodeMap.find(places, "cafe"))
        assertEquals(0, NodeMap.find(places, " CASA "))     // whole name wins over «Casa de Ana»
        assertEquals(3, NodeMap.find(places, "ana"))
        assertEquals(1, NodeMap.find(places, "co"))         // only «Coche» has it
        assertNull(NodeMap.find(places, "a"))               // part of several: not a guess
        assertNull(NodeMap.find(places, "9")); assertNull(NodeMap.find(places, "0")); assertNull(NodeMap.find(places, "  "))
    }
}
