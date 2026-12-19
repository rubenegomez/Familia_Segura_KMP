package com.familiasegura.domain.trip

import com.familiasegura.domain.geo.DwellEvaluator
import com.familiasegura.domain.model.ActiveTripState
import com.familiasegura.domain.model.GeoPoint

sealed interface SafetyState {
    /**
     * Regla de privacidad: el tracking/heartbeat solo debe correr en viaje activo o SOS.
     */
    val shouldTrackLocation: Boolean

    data object Idle : SafetyState {
        override val shouldTrackLocation: Boolean = false
    }

    data class TripActive(
        val trip: ActiveTripState,
        val dwellElapsedSec: Long = 0L,
        val lastSample: GeoPoint? = null,
        val lastBatteryPct: Int? = null,
    ) : SafetyState {
        override val shouldTrackLocation: Boolean = true
    }

    data class TripArrived(
        val tripId: String,
        val destLabel: String,
        val arrivedAtEpochSec: Long,
        val arrivedPoint: GeoPoint? = null,
        val wasOpenDestination: Boolean = false,
    ) : SafetyState {
        override val shouldTrackLocation: Boolean = false
    }

    data class TripOverdue(
        val trip: ActiveTripState,
        val lastSample: GeoPoint? = null,
        val lastBatteryPct: Int? = null,
    ) : SafetyState {
        override val shouldTrackLocation: Boolean = true
    }

    data class SosCountdown(
        val remainingSec: Int,
        val activeTrip: ActiveTripState? = null,
        val lastSample: GeoPoint? = null,
        val lastBatteryPct: Int? = null,
    ) : SafetyState {
        override val shouldTrackLocation: Boolean = true
    }

    data class SosActive(
        val activeTrip: ActiveTripState? = null,
        val startedAtEpochSec: Long,
        val lastSample: GeoPoint? = null,
        val lastBatteryPct: Int? = null,
    ) : SafetyState {
        override val shouldTrackLocation: Boolean = true
    }
}

sealed interface SafetyEvent {
    data class StartTrip(val trip: ActiveTripState) : SafetyEvent
    data class LocationSample(
        val point: GeoPoint,
        val batteryPct: Int?,
        val nowEpochSec: Long,
    ) : SafetyEvent

    data class EtaTick(val nowEpochSec: Long) : SafetyEvent
    data class ManualMarkArrived(val nowEpochSec: Long) : SafetyEvent
    data object CancelTrip : SafetyEvent
    data class StartSosCountdown(val durationSec: Int = 5) : SafetyEvent
    data class SosCountdownTick(val nowEpochSec: Long) : SafetyEvent
    data object CancelSosCountdown : SafetyEvent
    data object CancelActiveSos : SafetyEvent
}

class TripStateMachine(
    private val dwellEvaluator: DwellEvaluator = DwellEvaluator(dwellSeconds = 150L),
) {
    var state: SafetyState = SafetyState.Idle
        private set

    fun dispatch(event: SafetyEvent): SafetyState {
        state = reduce(state, event)
        return state
    }

    private fun reduce(current: SafetyState, event: SafetyEvent): SafetyState {
        return when (event) {
            is SafetyEvent.StartTrip -> {
                dwellEvaluator.reset()
                SafetyState.TripActive(trip = event.trip)
            }

            is SafetyEvent.LocationSample -> when (current) {
                is SafetyState.TripActive -> {
                    if (current.trip.isOpenDestination) {
                        current.copy(
                            lastSample = event.point,
                            lastBatteryPct = event.batteryPct,
                        )
                    } else {
                        val dwell = dwellEvaluator.evaluate(
                            current = event.point,
                            destination = current.trip.destination,
                            radiusMeters = current.trip.radiusMeters,
                            nowEpochSec = event.nowEpochSec,
                        )
                        if (dwell.confirmedArrived) {
                            dwellEvaluator.reset()
                            SafetyState.TripArrived(
                                tripId = current.trip.id,
                                destLabel = current.trip.destLabel,
                                arrivedAtEpochSec = event.nowEpochSec,
                                arrivedPoint = event.point,
                                wasOpenDestination = false,
                            )
                        } else {
                            current.copy(
                                dwellElapsedSec = dwell.elapsedSeconds,
                                lastSample = event.point,
                                lastBatteryPct = event.batteryPct,
                            )
                        }
                    }
                }

                is SafetyState.TripOverdue -> {
                    if (current.trip.isOpenDestination) {
                        current.copy(
                            lastSample = event.point,
                            lastBatteryPct = event.batteryPct,
                        )
                    } else {
                        val dwell = dwellEvaluator.evaluate(
                            current = event.point,
                            destination = current.trip.destination,
                            radiusMeters = current.trip.radiusMeters,
                            nowEpochSec = event.nowEpochSec,
                        )
                        if (dwell.confirmedArrived) {
                            dwellEvaluator.reset()
                            SafetyState.TripArrived(
                                tripId = current.trip.id,
                                destLabel = current.trip.destLabel,
                                arrivedAtEpochSec = event.nowEpochSec,
                                arrivedPoint = event.point,
                                wasOpenDestination = false,
                            )
                        } else {
                            current.copy(
                                lastSample = event.point,
                                lastBatteryPct = event.batteryPct,
                            )
                        }
                    }
                }

                is SafetyState.SosCountdown -> current.copy(
                    lastSample = event.point,
                    lastBatteryPct = event.batteryPct,
                )

                is SafetyState.SosActive -> current.copy(
                    lastSample = event.point,
                    lastBatteryPct = event.batteryPct,
                )

                SafetyState.Idle,
                is SafetyState.TripArrived,
                -> current
            }

            is SafetyEvent.EtaTick -> when (current) {
                is SafetyState.TripActive -> {
                    if (event.nowEpochSec >= current.trip.etaAtEpochSec) {
                        SafetyState.TripOverdue(
                            trip = current.trip,
                            lastSample = current.lastSample,
                            lastBatteryPct = current.lastBatteryPct,
                        )
                    } else {
                        current
                    }
                }

                else -> current
            }

            is SafetyEvent.ManualMarkArrived -> when (current) {
                is SafetyState.TripActive -> {
                    dwellEvaluator.reset()
                    SafetyState.TripArrived(
                        tripId = current.trip.id,
                        destLabel = current.trip.destLabel,
                        arrivedAtEpochSec = event.nowEpochSec,
                        arrivedPoint = current.lastSample,
                        wasOpenDestination = current.trip.isOpenDestination,
                    )
                }

                is SafetyState.TripOverdue -> {
                    dwellEvaluator.reset()
                    SafetyState.TripArrived(
                        tripId = current.trip.id,
                        destLabel = current.trip.destLabel,
                        arrivedAtEpochSec = event.nowEpochSec,
                        arrivedPoint = current.lastSample,
                        wasOpenDestination = current.trip.isOpenDestination,
                    )
                }

                else -> current
            }

            SafetyEvent.CancelTrip -> {
                dwellEvaluator.reset()
                SafetyState.Idle
            }

            is SafetyEvent.StartSosCountdown -> {
                val activeTrip = extractTrip(current)
                val lastSample = extractSample(current)
                val lastBattery = extractBattery(current)
                if (current is SafetyState.SosActive || current is SafetyState.SosCountdown) {
                    current
                } else {
                    SafetyState.SosCountdown(
                        remainingSec = event.durationSec.coerceAtLeast(1),
                        activeTrip = activeTrip,
                        lastSample = lastSample,
                        lastBatteryPct = lastBattery,
                    )
                }
            }

            is SafetyEvent.SosCountdownTick -> when (current) {
                is SafetyState.SosCountdown -> {
                    val next = current.remainingSec - 1
                    if (next <= 0) {
                        SafetyState.SosActive(
                            activeTrip = current.activeTrip,
                            startedAtEpochSec = event.nowEpochSec,
                            lastSample = current.lastSample,
                            lastBatteryPct = current.lastBatteryPct,
                        )
                    } else {
                        current.copy(remainingSec = next)
                    }
                }

                else -> current
            }

            SafetyEvent.CancelSosCountdown -> when (current) {
                is SafetyState.SosCountdown -> restoreFromSos(
                    trip = current.activeTrip,
                    lastSample = current.lastSample,
                    lastBatteryPct = current.lastBatteryPct,
                )

                else -> current
            }

            SafetyEvent.CancelActiveSos -> when (current) {
                is SafetyState.SosActive -> restoreFromSos(
                    trip = current.activeTrip,
                    lastSample = current.lastSample,
                    lastBatteryPct = current.lastBatteryPct,
                )

                else -> current
            }
        }
    }

    private fun extractTrip(state: SafetyState): ActiveTripState? = when (state) {
        is SafetyState.TripActive -> state.trip
        is SafetyState.TripOverdue -> state.trip
        is SafetyState.SosCountdown -> state.activeTrip
        is SafetyState.SosActive -> state.activeTrip
        SafetyState.Idle, is SafetyState.TripArrived -> null
    }

    private fun extractSample(state: SafetyState): GeoPoint? = when (state) {
        is SafetyState.TripActive -> state.lastSample
        is SafetyState.TripOverdue -> state.lastSample
        is SafetyState.SosCountdown -> state.lastSample
        is SafetyState.SosActive -> state.lastSample
        SafetyState.Idle, is SafetyState.TripArrived -> null
    }

    private fun extractBattery(state: SafetyState): Int? = when (state) {
        is SafetyState.TripActive -> state.lastBatteryPct
        is SafetyState.TripOverdue -> state.lastBatteryPct
        is SafetyState.SosCountdown -> state.lastBatteryPct
        is SafetyState.SosActive -> state.lastBatteryPct
        SafetyState.Idle, is SafetyState.TripArrived -> null
    }

    private fun restoreFromSos(
        trip: ActiveTripState?,
        lastSample: GeoPoint?,
        lastBatteryPct: Int?,
    ): SafetyState {
        return if (trip != null) {
            SafetyState.TripActive(
                trip = trip,
                lastSample = lastSample,
                lastBatteryPct = lastBatteryPct,
            )
        } else {
            SafetyState.Idle
        }
    }
}
