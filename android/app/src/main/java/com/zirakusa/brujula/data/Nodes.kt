package com.zirakusa.brujula.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max

/** One leg of a route: from one point to the next, its distance (m) and its direction from true north (degrees). */
data class Leg(val from: String, val to: String, val metres: Double, val bearing: Float)

/**
 * The saved places as a map of nodes: each place (and «Tú», where the phone is) is a node at x/y metres east/north of
 * the group's centre, joined in the order they were saved (the route). Pure, with tests; the screen only draws it.
 */
data class NodeMap(val nodes: List<Node>, val legs: List<Leg>, val total: Double) {
    /** A node: its name, number (1, 2…; 0 is «Tú») and where it sits, in metres east (x) and north (y) of the centre. */
    data class Node(val name: String, val number: Int, val at: LatLon, val x: Double, val y: Double)

    /** Half the side the map needs, in metres; at least [MIN_SPAN] so one point does not fill the screen. */
    val span: Double get() = max(MIN_SPAN, nodes.maxOfOrNull { max(abs(it.x), abs(it.y)) } ?: 0.0)

    /** The node's place on a square of [size] pixels with [margin] pixels free at each side; north is up. */
    fun pixel(node: Node, size: Float, margin: Float): Pair<Float, Float> {
        val scale = (size / 2 - margin) / span
        return (size / 2 + node.x * scale).toFloat() to (size / 2 - node.y * scale).toFloat()
    }

    /** A round length for the scale bar (1, 2 or 5 × 10ⁿ m), at most half of [span]. */
    val scaleBar: Double get() {
        val target = span / 2
        var unit = 1.0
        while (unit * 10 <= target) unit *= 10
        return listOf(5.0, 2.0, 1.0).map { it * unit }.first { it <= target }
    }

    companion object {
        const val MIN_SPAN = 50.0
        const val HERE = "Tú"
        private const val EARTH = 6_371_000.0

        fun of(places: List<Place>, here: LatLon? = null): NodeMap {
            val all = places.map { it.at } + listOfNotNull(here)
            if (all.isEmpty()) return NodeMap(emptyList(), emptyList(), 0.0)
            // A flat projection around the middle: good to a few metres over tens of kilometres.
            val lat0 = all.sumOf { it.latitude } / all.size
            val lon0 = all.sumOf { it.longitude } / all.size
            val k = cos(lat0 * PI / 180)
            fun node(name: String, number: Int, at: LatLon) = Node(name, number, at,
                (at.longitude - lon0) * PI / 180 * EARTH * k, (at.latitude - lat0) * PI / 180 * EARTH)
            val nodes = places.mapIndexed { i, p -> node(p.name, i + 1, p.at) } + listOfNotNull(here?.let { node(HERE, 0, it) })
            val legs = route(places)
            return NodeMap(nodes, legs, legs.sumOf { it.metres })
        }

        /** The legs between the places, in the order they were saved. */
        fun route(places: List<Place>) = places.zipWithNext(::leg)

        fun leg(from: Place, to: Place) = Leg(from.name, to.name, Geo.distance(from.at, to.at), Geo.bearing(from.at, to.at))

        /**
         * A saved place by what someone typed or said: its number (1, 2…) or its name, ignoring case and accents; a whole
         * name wins over part of one. Null when none matches, or when a part matches more than one.
         */
        fun find(places: List<Place>, query: String): Int? {
            val q = fold(query)
            if (q.isEmpty()) return null
            q.toIntOrNull()?.let { n -> return (n - 1).takeIf { it in places.indices } }
            places.indexOfFirst { fold(it.name) == q }.takeIf { it >= 0 }?.let { return it }
            return places.indices.filter { fold(places[it].name).contains(q) }.singleOrNull()
        }

        private fun fold(text: String) = java.text.Normalizer.normalize(text.trim().lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
    }
}
