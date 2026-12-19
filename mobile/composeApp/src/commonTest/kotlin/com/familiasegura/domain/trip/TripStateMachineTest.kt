package com.familiasegura.domain.trip

import com.familiasegura.domain.geo.DwellEvaluator
import com.familiasegura.domain.model.ActiveTripState
import com.familiasegura.domain.model.GeoPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TripStateMachineTest {

    private val dest = GeoPoint(-34.603722, -58.381592)
    private val sampleTrip = ActiveTripState(
        id = "trip-1",
        destLabel = "Casa",
        destination = dest,
        radiusMeters = 150,
        etaMinutes = 25,
        startedAtEpochSec = 1000L,
        etaAtEpochSec = 2500L,
    )

    @Test
    fun privacyTrackingRunsOnlyDuringActiveTripOrSos() {
        val sm = TripStateMachine(DwellEvaluator(dwellSeconds = 150L))
        assertIs<SafetyState.Idle>(sm.state)
        assertFalse(sm.state.shouldTrackLocation)

        sm.dispatch(SafetyEvent.StartTrip(sampleTrip))
        assertIs<SafetyState.TripActive>(sm.state)
        assertTrue(sm.state.shouldTrackLocation)

        // Entra a geocerca y permanece 150s -> Llegó bien y se apaga el rastreo
        sm.dispatch(SafetyEvent.LocationSample(dest, batteryPct = 80, nowEpochSec = 1500L))
        assertIs<SafetyState.TripActive>(sm.state)

        sm.dispatch(SafetyEvent.LocationSample(dest, batteryPct = 79, nowEpochSec = 1650L))
        val arrived = assertIs<SafetyState.TripArrived>(sm.state)
        assertEquals("Casa", arrived.destLabel)
        assertFalse(arrived.shouldTrackLocation)
    }

    @Test
    fun etaExpirationTransitionsToOverdue() {
        val sm = TripStateMachine()
        sm.dispatch(SafetyEvent.StartTrip(sampleTrip))

        sm.dispatch(SafetyEvent.EtaTick(nowEpochSec = 2499L))
        assertIs<SafetyState.TripActive>(sm.state)

        sm.dispatch(SafetyEvent.EtaTick(nowEpochSec = 2500L))
        val overdue = assertIs<SafetyState.TripOverdue>(sm.state)
        assertTrue(overdue.shouldTrackLocation)
    }

    @Test
    fun sosCountdownCanBeCancelledOrActivatedAtZero() {
        val sm = TripStateMachine()
        sm.dispatch(SafetyEvent.StartSosCountdown(durationSec = 5))
        val c1 = assertIs<SafetyState.SosCountdown>(sm.state)
        assertEquals(5, c1.remainingSec)
        assertTrue(c1.shouldTrackLocation)

        sm.dispatch(SafetyEvent.SosCountdownTick(nowEpochSec = 101L))
        assertEquals(4, assertIs<SafetyState.SosCountdown>(sm.state).remainingSec)

        // Cancelación antes de llegar a 0 vuelve a Idle
        sm.dispatch(SafetyEvent.CancelSosCountdown)
        assertIs<SafetyState.Idle>(sm.state)
        assertFalse(sm.state.shouldTrackLocation)

        // Nueva cuenta regresiva hasta 0 activa SOS
        sm.dispatch(SafetyEvent.StartSosCountdown(durationSec = 2))
        sm.dispatch(SafetyEvent.SosCountdownTick(nowEpochSec = 201L))
        sm.dispatch(SafetyEvent.SosCountdownTick(nowEpochSec = 202L))
        val activeSos = assertIs<SafetyState.SosActive>(sm.state)
        assertTrue(activeSos.shouldTrackLocation)

        sm.dispatch(SafetyEvent.CancelActiveSos)
        assertIs<SafetyState.Idle>(sm.state)
    }

    @Test
    fun sosCountdownPreservesLocationSampleWhenActivatingSos() {
        val sm = TripStateMachine()
        sm.dispatch(SafetyEvent.StartSosCountdown(durationSec = 2))
        sm.dispatch(SafetyEvent.LocationSample(dest, batteryPct = 65, nowEpochSec = 300L))
        sm.dispatch(SafetyEvent.SosCountdownTick(nowEpochSec = 301L))
        sm.dispatch(SafetyEvent.SosCountdownTick(nowEpochSec = 302L))

        val activeSos = assertIs<SafetyState.SosActive>(sm.state)
        assertEquals(dest, activeSos.lastSample)
        assertEquals(65, activeSos.lastBatteryPct)
    }

    @Test
    fun arrivalInsideGeofenceWorksEvenAfterEtaOverdue() {
        val sm = TripStateMachine(DwellEvaluator(dwellSeconds = 150L))
        val trip = ActiveTripState(
            id = "t-over",
            destLabel = "Trabajo",
            destination = dest,
            radiusMeters = 150,
            etaMinutes = 15,
            startedAtEpochSec = 1000L,
            etaAtEpochSec = 1900L,
        )
        sm.dispatch(SafetyEvent.StartTrip(trip))
        sm.dispatch(SafetyEvent.EtaTick(nowEpochSec = 1901L))
        assertIs<SafetyState.TripOverdue>(sm.state)

        sm.dispatch(SafetyEvent.LocationSample(dest, batteryPct = 70, nowEpochSec = 2000L))
        assertIs<SafetyState.TripOverdue>(sm.state)

        sm.dispatch(SafetyEvent.LocationSample(dest, batteryPct = 69, nowEpochSec = 2150L))
        val arrived = assertIs<SafetyState.TripArrived>(sm.state)
        assertEquals("t-over", arrived.tripId)
    }

    @Test
    fun openDestinationTripNeverAutoArrivesAtZeroCoordsAndSavesManualPoint() {
        val sm = TripStateMachine(DwellEvaluator(dwellSeconds = 150L))
        val openTrip = ActiveTripState(
            id = "t-open",
            destLabel = "Destino libre",
            destination = GeoPoint(0.0, 0.0),
            radiusMeters = 0,
            etaMinutes = 60,
            startedAtEpochSec = 1000L,
            etaAtEpochSec = 4600L,
            isOpenDestination = true,
        )
        sm.dispatch(SafetyEvent.StartTrip(openTrip))
        sm.dispatch(SafetyEvent.LocationSample(GeoPoint(0.0, 0.0), batteryPct = 80, nowEpochSec = 1100L))
        sm.dispatch(SafetyEvent.LocationSample(GeoPoint(0.0, 0.0), batteryPct = 79, nowEpochSec = 1400L))
        assertIs<SafetyState.TripActive>(sm.state)

        val arrivedGps = GeoPoint(-31.4201, -64.1888)
        sm.dispatch(SafetyEvent.LocationSample(arrivedGps, batteryPct = 78, nowEpochSec = 1500L))
        sm.dispatch(SafetyEvent.ManualMarkArrived(nowEpochSec = 1520L))

        val arrived = assertIs<SafetyState.TripArrived>(sm.state)
        assertEquals("t-open", arrived.tripId)
        assertTrue(arrived.wasOpenDestination)
        assertEquals(arrivedGps, arrived.arrivedPoint)
        assertFalse(arrived.shouldTrackLocation)
    }
}
