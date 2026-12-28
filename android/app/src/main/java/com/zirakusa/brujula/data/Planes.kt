package com.zirakusa.brujula.data

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** A line in the rock: where it goes down to and how much, in degrees. */
data class RockLine(val trend: Double, val plunge: Double)

/** A flat face of rock. Right-hand rule: looking along the strike, it dips to the right. Pure. */
data class RockPlane(val strike: Double, val dip: Double) {
    val dipDirection get() = turn(strike + 90)
    /** The line at right angles to it, downwards. */
    val pole get() = RockLine(turn(strike + 270), 90 - dip)

    /** How steep it looks on a vertical cut in that direction. */
    fun apparentDip(section: Double) = deg(atan(tan(rad(dip)) * abs(sin(rad(section - strike)))))
    fun angleTo(other: RockPlane) = deg(acos(abs(dot(normal(), other.normal())).coerceAtMost(1.0)))
    /** Where two planes meet (a fold's axis, a wedge); null when they are parallel. */
    fun meets(other: RockPlane): RockLine? {
        val (a, b) = normal() to other.normal()
        var x = a[1] * b[2] - a[2] * b[1]; var y = a[2] * b[0] - a[0] * b[2]; var z = a[0] * b[1] - a[1] * b[0]
        val size = sqrt(x * x + y * y + z * z)
        if (size < 1e-6) return null
        if (z > 0) { x = -x; y = -y; z = -z }
        return RockLine(turn(deg(atan2(x, y))), deg(asin((-z / size).coerceIn(-1.0, 1.0))))
    }

    /** «N45°E / 30°SE», as on a Brunton. */
    val quadrantText get(): String {
        val r = turn(strike).rem(180.0).roundToInt() % 180
        val s = when { r == 0 -> "N-S"; r == 90 -> "E-W"; r < 90 -> "N$r°E"; else -> "N${180 - r}°W" }
        return "$s / ${dip.roundToInt()}°${octant(dipDirection)}"
    }

    /** East, north, up. */
    private fun normal(): DoubleArray { val d = rad(dip); val a = rad(dipDirection); return doubleArrayOf(sin(d) * sin(a), sin(d) * cos(a), cos(d)) }

    private companion object {
        fun rad(d: Double) = Math.toRadians(d)
        fun deg(r: Double) = Math.toDegrees(r)
        fun turn(d: Double) = ((d % 360) + 360) % 360
        fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        fun octant(a: Double) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[((turn(a) + 22.5) / 45).toInt() % 8]
    }
}
