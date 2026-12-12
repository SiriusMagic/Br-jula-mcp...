package com.zirakusa.brujula.data

import kotlin.math.ceil
import kotlin.math.floor

/** Una marca de una regla: su valor y si es larga (con número) o corta. */
data class Mark(val value: Int, val major: Boolean)

/**
 * Las dos reglas de la pantalla principal, sin Android. La de rumbo (abajo) es fija de 0° a 360° y el indicador se
 * mueve; la de altitud (a la derecha) se desplaza para que la altitud actual quede siempre a media altura.
 */
object Scales {
    /** Marcas de la regla de rumbo: una cada [minor]°, larga (con número) cada [major]°. */
    fun heading(minor: Int = 5, major: Int = 30): List<Mark> = (0..360 step minor).map { Mark(it, it % major == 0) }

    /** Cada cuántos grados lleva número la regla de rumbo para que los números no se toquen en [widthDp]. */
    fun headingLabelStep(widthDp: Float, minGapDp: Float = 40f): Int =
        listOf(30, 60, 90).firstOrNull { widthDp * it / 360f >= minGapDp } ?: 90

    /** Posición (0..1) de [degrees] en la regla de rumbo. */
    fun headingFraction(degrees: Float): Float = Angles.wrap(degrees) / 360f

    /**
     * Marcas de la regla de altitud alrededor de [center] m, cubriendo [span] m: una cada [minor] m, larga cada
     * [major] m. Los valores son enteros de metros.
     */
    fun altitude(center: Double, span: Int = 60, minor: Int = 2, major: Int = 10): List<Mark> {
        val from = (floor((center - span / 2.0) / minor) * minor).toInt()
        val to = (ceil((center + span / 2.0) / minor) * minor).toInt()
        return (from..to step minor).map { Mark(it, Math.floorMod(it, major) == 0) }
    }

    /** Posición (0..1, de arriba abajo) del valor [value] en la regla de altitud centrada en [center] con [span] m. */
    fun altitudeFraction(value: Int, center: Double, span: Int = 60): Float = (0.5 - (value - center) / span).toFloat()
}
