package com.familiasegura.domain.geo

import com.familiasegura.domain.model.GeoPoint
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_RADIUS_METERS = 6_371_000.0

private fun Double.toRadians(): Double = this * PI / 180.0

fun haversineMeters(a: GeoPoint, b: GeoPoint): Double {
    val dLat = (b.lat - a.lat).toRadians()
    val dLng = (b.lng - a.lng).toRadians()
    val lat1 = a.lat.toRadians()
    val lat2 = b.lat.toRadians()

    val sinDLat = sin(dLat / 2.0)
    val sinDLng = sin(dLng / 2.0)
    val h = sinDLat.pow(2) + cos(lat1) * cos(lat2) * sinDLng.pow(2)
    val c = 2.0 * atan2(sqrt(h), sqrt(1.0 - h))
    return EARTH_RADIUS_METERS * c
}

data class DwellResult(
    val insideGeofence: Boolean,
    val elapsedSeconds: Long,
    val confirmedArrived: Boolean,
)

/**
 * Valida permanencia continua dentro de la geocerca para evitar falsos positivos al pasar cerca.
 */
class DwellEvaluator(
    private val dwellSeconds: Long = 150L,
) {
    var enteredAtEpochSec: Long? = null
        private set

    fun reset() {
        enteredAtEpochSec = null
    }

    fun evaluate(
        current: GeoPoint,
        destination: GeoPoint,
        radiusMeters: Int,
        nowEpochSec: Long,
    ): DwellResult {
        val distance = haversineMeters(current, destination)
        if (distance > radiusMeters.toDouble()) {
            enteredAtEpochSec = null
            return DwellResult(
                insideGeofence = false,
                elapsedSeconds = 0L,
                confirmedArrived = false,
            )
        }

        val entered = enteredAtEpochSec ?: nowEpochSec.also { enteredAtEpochSec = it }
        val elapsed = (nowEpochSec - entered).coerceAtLeast(0L)
        return DwellResult(
            insideGeofence = true,
            elapsedSeconds = elapsed,
            confirmedArrived = elapsed >= dwellSeconds,
        )
    }
}
