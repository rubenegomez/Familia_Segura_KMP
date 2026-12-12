package com.familiasegura.domain.geo

import com.familiasegura.domain.model.GeoPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GeoMathTest {

    @Test
    fun haversineReturnsZeroForSamePointAndApproxExpectedDistance() {
        val obelisco = GeoPoint(-34.603722, -58.381592)
        assertEquals(0.0, haversineMeters(obelisco, obelisco), absoluteTolerance = 0.01)

        // ~150m al norte (aprox 0.00135 grados de latitud)
        val nearby = GeoPoint(-34.602372, -58.381592)
        val dist = haversineMeters(obelisco, nearby)
        assertTrue(dist in 140.0..160.0, "Distancia esperada ~150m, fue $dist")
    }

    @Test
    fun dwellEvaluatorResetsOnExitAndConfirmsAfterDwellTime() {
        val dest = GeoPoint(-34.603722, -58.381592)
        val inside = GeoPoint(-34.603600, -58.381592)
        val outside = GeoPoint(-34.610000, -58.381592)

        val evaluator = DwellEvaluator(dwellSeconds = 150L)

        // Entra a t=1000
        val r1 = evaluator.evaluate(inside, dest, radiusMeters = 150, nowEpochSec = 1000L)
        assertTrue(r1.insideGeofence)
        assertFalse(r1.confirmedArrived)

        // Sale a t=1060 -> resetea timer
        val r2 = evaluator.evaluate(outside, dest, radiusMeters = 150, nowEpochSec = 1060L)
        assertFalse(r2.insideGeofence)
        assertEquals(0L, r2.elapsedSeconds)
        assertFalse(r2.confirmedArrived)

        // Vuelve a entrar a t=1100
        val r3 = evaluator.evaluate(inside, dest, radiusMeters = 150, nowEpochSec = 1100L)
        assertTrue(r3.insideGeofence)
        assertFalse(r3.confirmedArrived)

        // Sigue adentro 150s despues (t=1250) -> confirma llegada
        val r4 = evaluator.evaluate(inside, dest, radiusMeters = 150, nowEpochSec = 1250L)
        assertTrue(r4.insideGeofence)
        assertTrue(r4.confirmedArrived)
    }
}
