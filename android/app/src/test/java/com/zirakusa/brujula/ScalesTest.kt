package com.zirakusa.brujula

import com.zirakusa.brujula.data.Scales
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las reglas de rumbo y de altitud: marcas alineadas, números que no se tocan y la altitud siempre a media altura. */
class ScalesTest {
    @Test fun laReglaDeRumboVaDe0a360ConNumeroCada30() {
        val marks = Scales.heading()
        assertEquals(0, marks.first().value); assertEquals(360, marks.last().value)
        assertEquals((0..360 step 30).toList(), marks.filter { it.major }.map { it.value })
        assertTrue(marks.zipWithNext().all { (a, b) -> b.value - a.value == 5 })
    }

    @Test fun losNumerosDelRumboSeEspacianSiNoCaben() {
        assertEquals(30, Scales.headingLabelStep(800f))  // horizontal: cada 30°
        assertEquals(60, Scales.headingLabelStep(380f))  // vertical estrecho: cada 60°
        assertEquals(90, Scales.headingLabelStep(150f))
    }

    @Test fun elRumboSeColocaEnSuSitio() {
        assertEquals(0.5f, Scales.headingFraction(180f), 1e-6f)
        assertEquals(0.5f, Scales.headingFraction(-180f), 1e-6f)
        assertEquals(0f, Scales.headingFraction(360f), 1e-6f)
    }

    @Test fun laAltitudActualQuedaAMediaAlturaYLasMarcasCadaDosMetros() {
        val center = 2817.4
        val marks = Scales.altitude(center)
        assertTrue(marks.first().value <= center - 30 && marks.last().value >= center + 30)
        assertTrue(marks.zipWithNext().all { (a, b) -> b.value - a.value == 2 })
        assertTrue(marks.filter { it.major }.all { it.value % 10 == 0 })
        assertEquals(0.5f, Scales.altitudeFraction(2817, 2817.0), 1e-6f)
        assertTrue(Scales.altitudeFraction(2827, center) < 0.5f) // más alto, más arriba
        // Bajo el nivel del mar también: −10 es una marca larga.
        assertTrue(Scales.altitude(-5.0).any { it.value == -10 && it.major })
    }
}
