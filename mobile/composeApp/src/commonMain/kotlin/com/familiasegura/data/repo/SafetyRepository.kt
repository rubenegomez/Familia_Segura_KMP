package com.familiasegura.data.repo

import com.familiasegura.AppBuildConfig
import com.familiasegura.data.local.db.FamiliaSeguraDb
import com.familiasegura.data.remote.ApiClient
import com.familiasegura.data.remote.ApiException
import com.familiasegura.data.remote.AuthSessionDto
import com.familiasegura.data.remote.CircleAlertDto
import com.familiasegura.data.remote.CircleDetailDto
import com.familiasegura.data.remote.CreateCircleDto
import com.familiasegura.data.remote.CreateExternalContactDto
import com.familiasegura.data.remote.ExternalContactLinkDto
import com.familiasegura.data.remote.JoinCircleDto
import com.familiasegura.data.remote.PlaceCreateDto
import com.familiasegura.data.remote.PlaceDto
import com.familiasegura.data.remote.PlaceUpdateDto
import com.familiasegura.data.remote.ReleaseInfoDto
import com.familiasegura.data.remote.SosAckDto
import com.familiasegura.data.remote.SosCancelDto
import com.familiasegura.data.remote.SosTriggerDto
import com.familiasegura.data.remote.TripArriveDto
import com.familiasegura.data.remote.TripDto
import com.familiasegura.data.remote.TripHeartbeatDto
import com.familiasegura.data.remote.TripStartDto
import com.familiasegura.data.remote.UpdateDeviceDto
import com.familiasegura.data.remote.UpdateMemberDto
import com.familiasegura.domain.model.ActiveTripState
import com.familiasegura.domain.model.AppPreferences
import com.familiasegura.domain.model.EmergencyContact
import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.domain.model.Place
import com.familiasegura.domain.model.PlaceCategory
import com.familiasegura.domain.model.RoutineRepeatMode
import com.familiasegura.domain.model.SavedCircleAccount
import com.familiasegura.domain.model.TripRoutine
import com.familiasegura.domain.model.formatEtaLabel
import com.familiasegura.domain.model.removeCircleAccount
import com.familiasegura.domain.model.removeContact
import com.familiasegura.domain.model.removeRoutine
import com.familiasegura.domain.model.toggleRoutine
import com.familiasegura.domain.model.upsertCircleAccount
import com.familiasegura.domain.model.upsertContact
import com.familiasegura.domain.model.upsertRoutine
import com.familiasegura.domain.security.AdminModeAuth
import com.familiasegura.domain.trip.SafetyEvent
import com.familiasegura.domain.trip.SafetyState
import com.familiasegura.domain.trip.TripStateMachine
import com.familiasegura.platform.AlertSoundController
import com.familiasegura.platform.DeviceLocationSample
import com.familiasegura.platform.EmergencyDialer
import com.familiasegura.platform.GeofenceEngine
import com.familiasegura.platform.LocationEventBridge
import com.familiasegura.platform.LocationTracker
import com.familiasegura.platform.NotificationBridge
import com.familiasegura.platform.RoutineScheduler
import com.familiasegura.platform.SecureStorage
import com.familiasegura.platform.WhatsAppShareLauncher
import com.familiasegura.platform.createDatabaseDriver
import com.familiasegura.platform.currentEpochSeconds
import com.familiasegura.platform.currentPlatformName
import com.familiasegura.platform.fetchCurrentLocation
import com.familiasegura.platform.provideAlertSoundController
import com.familiasegura.platform.provideEmergencyDialer
import com.familiasegura.platform.provideGeofenceEngine
import com.familiasegura.platform.provideLocationTracker
import com.familiasegura.platform.provideRoutineScheduler
import com.familiasegura.platform.provideSecureStorage
import com.familiasegura.platform.provideWhatsAppShareLauncher
import com.familiasegura.platform.requestRuntimePermissions
import com.familiasegura.platform.showLocalStatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class SessionInfo(
    val circleId: String,
    val circleName: String,
    val memberId: String,
    val displayName: String,
    val role: String,
)

data class LocalNotice(
    val id: Long,
    val title: String,
    val body: String,
    val epochSec: Long,
)

data class CrossCircleTripItem(
    val tripId: String,
    val circleId: String,
    val circleName: String,
    val memberId: String,
    val memberName: String,
    val destLabel: String,
    val status: String,
)

data class AppUiState(
    val session: SessionInfo? = null,
    val savedCircles: List<SavedCircleAccount> = emptyList(),
    val circle: CircleDetailDto? = null,
    val places: List<Place> = emptyList(),
    val circleTrips: List<TripDto> = emptyList(),
    val allCirclesTrips: List<CrossCircleTripItem> = emptyList(),
    val circleAlerts: List<CircleAlertDto> = emptyList(),
    val localNotices: List<LocalNotice> = emptyList(),
    val unreadAlertsCount: Int = 0,
    val safetyState: SafetyState = SafetyState.Idle,
    val preferences: AppPreferences = AppPreferences(),
    val emergencyContacts: List<EmergencyContact> = emptyList(),
    val tripRoutines: List<TripRoutine> = emptyList(),
    val lastExternalLink: ExternalContactLinkDto? = null,
    val serverBaseUrl: String = ApiClient.DEFAULT_BASE_URL,
    val pendingOutboxCount: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val healthSummary: String? = null,
    val availableUpdate: ReleaseInfoDto? = null,
    val showTutorial: Boolean = false,
    val isAdminMode: Boolean = false,
)

class SafetyRepository(
    private val scope: CoroutineScope,
    private val secureStorage: SecureStorage = provideSecureStorage(),
    private val locationTracker: LocationTracker = provideLocationTracker(),
    private val geofenceEngine: GeofenceEngine = provideGeofenceEngine(),
    private val soundController: AlertSoundController = provideAlertSoundController(),
    private val whatsAppShare: WhatsAppShareLauncher = provideWhatsAppShareLauncher(),
    private val emergencyDialer: EmergencyDialer = provideEmergencyDialer(),
    private val routineScheduler: RoutineScheduler = provideRoutineScheduler(),
) {
    private val db = FamiliaSeguraDb(createDatabaseDriver())
    private val queries = db.familiaSeguraQueries
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val stateMachine = TripStateMachine()
    private val seenAlertIds = mutableSetOf<String>()
    private val dismissedAlertIds = secureStorage.getDismissedAlertIds().toMutableSet()
    private var alertsBootstrapped = false
    private var noticeSeq = 0L
    private var lastObservedInfo: String? = null
    private var activeSosExtraTokens: List<String> = emptyList()

    private val api = ApiClient(
        baseUrlProvider = { _uiState.value.serverBaseUrl },
        tokenProvider = { secureStorage.getAuthToken() },
    )

    private val outbox = OfflineOutboxProcessor(
        store = SqlDelightOutboxStore(db),
        sender = object : OutboxSender {
            override suspend fun send(endpoint: String, payloadJson: String): Boolean {
                return runCatching {
                    api.postRawJson(endpoint, payloadJson)
                    true
                }.getOrDefault(false)
            }
        },
    )

    private val initialAdminMode = AppBuildConfig.IS_BETA && secureStorage.isAdminModeEnabled()

    private val _uiState = MutableStateFlow(
        AppUiState(
            serverBaseUrl = if (initialAdminMode) {
                secureStorage.getServerUrl() ?: ApiClient.DEFAULT_BASE_URL
            } else {
                ApiClient.DEFAULT_BASE_URL
            },
            savedCircles = loadInitialSavedCircles(),
            emergencyContacts = loadInitialEmergencyContacts(),
            tripRoutines = loadInitialTripRoutines(),
            preferences = AppPreferences(
                sosAllCircles = secureStorage.isSosAllCirclesEnabled(),
            ),
            showTutorial = !secureStorage.hasCompletedTutorial(),
            isAdminMode = initialAdminMode,
        ),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        restoreFromLocalDb()
        observeLocationSamples()
        observePushNotifications()
        observeLocalNotices()
        scope.launch {
            checkForAppUpdate()
        }
        val activeSession = _uiState.value.session
        if (activeSession != null) {
            routineScheduler.syncRoutines(
                _uiState.value.tripRoutines.filter { it.circleId == activeSession.circleId },
            )
            scope.launch {
                flushOutboxNow()
                syncAllInternal()
            }
        }
    }

    private fun restoreFromLocalDb() {
        val sessionRow = queries.selectSession().executeAsOneOrNull()
        val cachedPlaces = queries.selectAllPlaces().executeAsList().map { row ->
            Place(
                id = row.id,
                name = row.name,
                category = runCatching { PlaceCategory.valueOf(row.category) }
                    .getOrDefault(PlaceCategory.OTHER),
                location = GeoPoint(row.lat, row.lng),
                radiusMeters = row.radius_m.toInt(),
            )
        }
        val activeRow = queries.selectActiveTrip().executeAsOneOrNull()
        if (activeRow != null) {
            val activeTrip = ActiveTripState(
                id = activeRow.id,
                destLabel = activeRow.dest_label,
                destination = GeoPoint(activeRow.dest_lat, activeRow.dest_lng),
                radiusMeters = activeRow.dest_radius_m.toInt(),
                etaMinutes = activeRow.eta_minutes.toInt(),
                startedAtEpochSec = activeRow.started_at_epoch_sec,
                etaAtEpochSec = activeRow.eta_at_epoch_sec,
                isOpenDestination = activeRow.dest_radius_m <= 0L,
            )
            stateMachine.dispatch(SafetyEvent.StartTrip(activeTrip))
            locationTracker.startTracking(activeTrip.id)
            if (!activeTrip.isOpenDestination) {
                geofenceEngine.registerDestination(
                    placeId = activeTrip.id,
                    center = activeTrip.destination,
                    radiusMeters = activeTrip.radiusMeters,
                )
            }
        }

        var migratedCircles = _uiState.value.savedCircles
        if (sessionRow != null) {
            secureStorage.saveSoundEnabled(sessionRow.sound_enabled != 0L)
        }
        if (sessionRow != null && migratedCircles.none { it.circleId == sessionRow.circle_id }) {
            val token = secureStorage.getAuthToken()
            if (!token.isNullOrBlank()) {
                migratedCircles = migratedCircles.upsertCircleAccount(
                    SavedCircleAccount(
                        circleId = sessionRow.circle_id,
                        circleName = sessionRow.circle_name,
                        memberId = sessionRow.member_id,
                        displayName = sessionRow.display_name,
                        role = sessionRow.role,
                        authToken = token,
                    ),
                )
                saveSavedCircles(migratedCircles)
            }
        }

        _uiState.update { state ->
            state.copy(
                session = sessionRow?.let {
                    SessionInfo(
                        circleId = it.circle_id,
                        circleName = it.circle_name,
                        memberId = it.member_id,
                        displayName = it.display_name,
                        role = it.role,
                    )
                },
                savedCircles = migratedCircles,
                preferences = sessionRow?.let {
                    AppPreferences(
                        accessibleMode = it.accessible_mode != 0L,
                        soundEnabled = it.sound_enabled != 0L,
                        sosAllCircles = secureStorage.isSosAllCirclesEnabled(),
                    )
                } ?: state.preferences,
                places = cachedPlaces,
                safetyState = stateMachine.state,
                pendingOutboxCount = outbox.pendingCount(),
            )
        }
    }

    private fun observeLocationSamples() {
        scope.launch {
            LocationEventBridge.samples.collect { sample ->
                handleLocationSample(sample)
            }
        }
    }

    private fun observePushNotifications() {
        scope.launch {
            NotificationBridge.fcmToken.collect { token ->
                if (!token.isNullOrBlank()) {
                    syncFcmTokenAllCircles(token)
                }
            }
        }
        scope.launch {
            NotificationBridge.incomingPushes.collect { push ->
                appendLocalNotice(title = push.title, body = push.body, incrementUnread = true)
                if (_uiState.value.session != null) {
                    syncAllInternal()
                }
            }
        }
    }

    private fun observeLocalNotices() {
        scope.launch {
            _uiState.collect { state ->
                val msg = state.infoMessage
                if (!msg.isNullOrBlank() && msg != lastObservedInfo) {
                    lastObservedInfo = msg
                    val title = state.session?.circleName ?: "Familia Segura"
                    appendLocalNotice(title = title, body = msg, incrementUnread = false)
                }
            }
        }
    }

    private fun appendLocalNotice(title: String, body: String, incrementUnread: Boolean) {
        val cleanBody = body.trim()
        if (cleanBody.isEmpty()) return
        val item = LocalNotice(
            id = ++noticeSeq,
            title = title,
            body = cleanBody,
            epochSec = currentEpochSeconds(),
        )
        _uiState.update { state ->
            state.copy(
                localNotices = (listOf(item) + state.localNotices).take(30),
                unreadAlertsCount = if (incrementUnread) state.unreadAlertsCount + 1 else state.unreadAlertsCount,
            )
        }
    }

    private suspend fun syncFcmTokenAllCircles(fcmToken: String) {
        val tokens = _uiState.value.savedCircles
            .map { it.authToken }
            .ifEmpty { listOfNotNull(secureStorage.getAuthToken()) }
            .distinct()
        tokens.forEach { bearer ->
            runCatching { api.registerFcmTokenForBearer(bearer, fcmToken) }
        }
    }

    private suspend fun handleLocationSample(sample: DeviceLocationSample) {
        val prev = stateMachine.state
        val next = stateMachine.dispatch(
            SafetyEvent.LocationSample(
                point = sample.point,
                batteryPct = sample.batteryPct,
                nowEpochSec = sample.epochSec,
            ),
        )
        _uiState.update { it.copy(safetyState = next) }

        val activeTripId = when (next) {
            is SafetyState.TripActive -> next.trip.id
            is SafetyState.TripOverdue -> next.trip.id
            is SafetyState.SosActive -> next.activeTrip?.id
            is SafetyState.SosCountdown -> next.activeTrip?.id
            else -> null
        }

        if (next is SafetyState.TripArrived && prev !is SafetyState.TripArrived) {
            completeArrival(
                tripId = next.tripId,
                point = sample.point,
                batteryPct = sample.batteryPct,
                destLabel = next.destLabel,
            )
            return
        }

        if (activeTripId != null && next.shouldTrackLocation) {
            val dto = TripHeartbeatDto(
                lat = sample.point.lat,
                lng = sample.point.lng,
                accuracyM = sample.accuracyMeters,
                batteryPct = sample.batteryPct,
            )
            runCatching {
                api.sendHeartbeat(activeTripId, dto)
            }.onFailure {
                outbox.enqueue(
                    endpoint = "trips/$activeTripId/heartbeat",
                    payloadJson = json.encodeToString(dto),
                    nowEpochSec = sample.epochSec,
                )
                _uiState.update { it.copy(pendingOutboxCount = outbox.pendingCount()) }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun dismissAvailableUpdate() {
        _uiState.update { it.copy(availableUpdate = null) }
    }

    fun openTutorial() {
        _uiState.update { it.copy(showTutorial = true) }
    }

    fun completeTutorial() {
        secureStorage.setTutorialCompleted(true)
        _uiState.update { it.copy(showTutorial = false) }
    }

    private suspend fun checkForAppUpdate() {
        runCatching { api.checkHealth() }.onSuccess { health ->
            val release = if (AppBuildConfig.IS_BETA) {
                health.releases?.beta
            } else {
                health.releases?.official
            }
            if (release != null &&
                release.versionCode > AppBuildConfig.VERSION_CODE &&
                release.downloadUrl.isNotBlank()
            ) {
                _uiState.update { it.copy(availableUpdate = release) }
            }
        }
    }

    fun updateServerUrl(rawUrl: String) {
        if (!AppBuildConfig.IS_BETA || !_uiState.value.isAdminMode) return
        val trimmed = rawUrl.trim().ifEmpty { ApiClient.DEFAULT_BASE_URL }
        val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        secureStorage.saveServerUrl(normalized)
        _uiState.update { it.copy(serverBaseUrl = normalized) }
    }

    fun unlockAdminMode(pin: String): Boolean {
        if (!AppBuildConfig.IS_BETA || !AdminModeAuth.verifyPin(pin)) return false
        secureStorage.setAdminModeEnabled(true)
        val savedUrl = secureStorage.getServerUrl() ?: ApiClient.DEFAULT_BASE_URL
        _uiState.update {
            it.copy(
                isAdminMode = true,
                serverBaseUrl = savedUrl,
                infoMessage = "Modo administrador activado",
            )
        }
        return true
    }

    fun lockAdminMode() {
        secureStorage.setAdminModeEnabled(false)
        _uiState.update {
            it.copy(
                isAdminMode = false,
                serverBaseUrl = ApiClient.DEFAULT_BASE_URL,
                infoMessage = "Modo administrador desactivado",
            )
        }
    }

    fun testHealth() {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.checkHealth() }
                .onSuccess { health ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            healthSummary = "Conectado (${health.service}): ${health.channels.joinToString()}",
                            infoMessage = "Servidor en línea",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            healthSummary = "Sin conexión",
                            errorMessage = readableError(err),
                        )
                    }
                }
        }
    }

    fun createCircle(circleName: String, displayName: String) {
        if (_uiState.value.session != null && stateMachine.state.shouldTrackLocation) {
            _uiState.update { it.copy(errorMessage = "Finalizá el viaje o SOS activo antes de cambiar de círculo") }
            return
        }
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            runCatching {
                api.createCircle(
                    CreateCircleDto(
                        circleName = circleName.trim(),
                        displayName = displayName.trim(),
                        platform = currentPlatformName(),
                        fcmToken = NotificationBridge.fcmToken.value,
                    ),
                )
            }.onSuccess { auth ->
                persistAuthSession(auth)
                syncAllInternal()
                _uiState.update {
                    it.copy(isLoading = false, infoMessage = "Círculo creado. Código: ${auth.inviteCode}")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun joinCircle(inviteCode: String, displayName: String) {
        if (_uiState.value.session != null && stateMachine.state.shouldTrackLocation) {
            _uiState.update { it.copy(errorMessage = "Finalizá el viaje o SOS activo antes de cambiar de círculo") }
            return
        }
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            runCatching {
                api.joinCircle(
                    JoinCircleDto(
                        inviteCode = inviteCode.trim().uppercase(),
                        displayName = displayName.trim(),
                        platform = currentPlatformName(),
                        fcmToken = NotificationBridge.fcmToken.value,
                    ),
                )
            }.onSuccess { auth ->
                persistAuthSession(auth)
                syncAllInternal()
                _uiState.update {
                    it.copy(isLoading = false, infoMessage = "Te uniste a ${auth.circleName}")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
            }
        }
    }

    private fun persistAuthSession(auth: AuthSessionDto) {
        secureStorage.saveAuthToken(auth.authToken)
        val account = SavedCircleAccount(
            circleId = auth.circleId,
            circleName = auth.circleName,
            memberId = auth.memberId,
            displayName = auth.displayName,
            role = auth.role,
            authToken = auth.authToken,
        )
        val updatedCircles = _uiState.value.savedCircles.upsertCircleAccount(account)
        saveSavedCircles(updatedCircles)
        queries.clearPlaces()
        queries.clearActiveTrip()
        stateMachine.dispatch(SafetyEvent.CancelTrip)
        val prefs = _uiState.value.preferences
        queries.upsertSession(
            circle_id = auth.circleId,
            circle_name = auth.circleName,
            member_id = auth.memberId,
            display_name = auth.displayName,
            role = auth.role,
            accessible_mode = if (prefs.accessibleMode) 1L else 0L,
            sound_enabled = if (prefs.soundEnabled) 1L else 0L,
        )
        _uiState.update {
            it.copy(
                session = SessionInfo(
                    circleId = auth.circleId,
                    circleName = auth.circleName,
                    memberId = auth.memberId,
                    displayName = auth.displayName,
                    role = auth.role,
                ),
                savedCircles = updatedCircles,
                circle = null,
                places = emptyList(),
                circleTrips = emptyList(),
                lastExternalLink = null,
                safetyState = stateMachine.state,
            )
        }
        routineScheduler.syncRoutines(
            _uiState.value.tripRoutines.filter { it.circleId == auth.circleId },
        )
    }

    fun switchCircle(circleId: String) {
        if (stateMachine.state.shouldTrackLocation) {
            _uiState.update { it.copy(errorMessage = "Finalizá el viaje o SOS activo antes de cambiar de círculo") }
            return
        }
        val target = _uiState.value.savedCircles.firstOrNull { it.circleId == circleId } ?: return
        if (_uiState.value.session?.circleId == circleId) {
            refreshCircle()
            return
        }
        secureStorage.saveAuthToken(target.authToken)
        queries.clearPlaces()
        queries.clearActiveTrip()
        stateMachine.dispatch(SafetyEvent.CancelTrip)
        val prefs = _uiState.value.preferences
        queries.upsertSession(
            circle_id = target.circleId,
            circle_name = target.circleName,
            member_id = target.memberId,
            display_name = target.displayName,
            role = target.role,
            accessible_mode = if (prefs.accessibleMode) 1L else 0L,
            sound_enabled = if (prefs.soundEnabled) 1L else 0L,
        )
        _uiState.update {
            it.copy(
                session = SessionInfo(
                    circleId = target.circleId,
                    circleName = target.circleName,
                    memberId = target.memberId,
                    displayName = target.displayName,
                    role = target.role,
                ),
                circle = null,
                places = emptyList(),
                circleTrips = emptyList(),
                lastExternalLink = null,
                safetyState = stateMachine.state,
                isLoading = true,
                errorMessage = null,
                infoMessage = "Cambiaste a ${target.circleName}",
            )
        }
        routineScheduler.syncRoutines(
            _uiState.value.tripRoutines.filter { it.circleId == target.circleId },
        )
        scope.launch {
            syncAllInternal()
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun leaveLocalCircle(circleId: String) {
        val isActive = _uiState.value.session?.circleId == circleId
        if (isActive && stateMachine.state.shouldTrackLocation) {
            _uiState.update { it.copy(errorMessage = "Finalizá el viaje o SOS activo antes de salir del círculo") }
            return
        }
        val updated = _uiState.value.savedCircles.removeCircleAccount(circleId)
        saveSavedCircles(updated)
        if (updated.isEmpty()) {
            logout()
            return
        }
        if (isActive) {
            _uiState.update { it.copy(savedCircles = updated) }
            switchCircle(updated.first().circleId)
        } else {
            _uiState.update {
                it.copy(
                    savedCircles = updated,
                    infoMessage = "Círculo quitado de este dispositivo",
                )
            }
        }
    }

    fun refreshCircle() {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            syncAllInternal()
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun refreshNotifications() {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.getCircleAlerts() }
                .onSuccess { alerts ->
                    seenAlertIds.addAll(alerts.map { it.id })
                    alertsBootstrapped = true
                    val visible = alerts.filter { it.id !in dismissedAlertIds }
                    _uiState.update {
                        it.copy(isLoading = false, circleAlerts = visible, unreadAlertsCount = 0)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun markNotificationsRead() {
        seenAlertIds.addAll(_uiState.value.circleAlerts.map { it.id })
        _uiState.update { it.copy(unreadAlertsCount = 0) }
    }

    fun dismissAlert(alertId: String) {
        dismissedAlertIds.add(alertId)
        secureStorage.saveDismissedAlertIds(dismissedAlertIds)
        _uiState.update { state ->
            state.copy(circleAlerts = state.circleAlerts.filterNot { it.id == alertId })
        }
    }

    fun clearReadNotifications() {
        val currentIds = _uiState.value.circleAlerts.map { it.id }
        dismissedAlertIds.addAll(currentIds)
        seenAlertIds.addAll(currentIds)
        secureStorage.saveDismissedAlertIds(dismissedAlertIds)
        _uiState.update { state ->
            state.copy(
                circleAlerts = emptyList(),
                localNotices = emptyList(),
                unreadAlertsCount = 0,
            )
        }
    }

    fun ackSosAlert(alertId: String) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.ackSos(SosAckDto(alertId)) }
                .onSuccess {
                    syncAllInternal()
                    _uiState.update {
                        it.copy(isLoading = false, infoMessage = "Confirmaste que viste la alerta")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
                }
        }
    }

    private suspend fun syncAllInternal() {
        if (_uiState.value.session == null) return
        NotificationBridge.fcmToken.value?.let { token ->
            syncFcmTokenAllCircles(token)
        }
        runCatching { api.getMyCircle() }.onSuccess { circle ->
            _uiState.update { it.copy(circle = circle) }
        }
        runCatching { api.listPlaces() }.onSuccess { placeDtos ->
            val domainPlaces = placeDtos.map { it.toDomain() }
            queries.clearPlaces()
            domainPlaces.forEach { p ->
                queries.upsertPlace(
                    id = p.id,
                    name = p.name,
                    category = p.category.name,
                    lat = p.location.lat,
                    lng = p.location.lng,
                    radius_m = p.radiusMeters.toLong(),
                )
            }
            _uiState.update { it.copy(places = domainPlaces) }
        }
        runCatching { api.getActiveTrip() }.onSuccess { activeDto ->
            if (activeDto != null) {
                val active = activeDto.toActiveState()
                queries.upsertActiveTrip(
                    id = active.id,
                    dest_label = active.destLabel,
                    dest_lat = active.destination.lat,
                    dest_lng = active.destination.lng,
                    dest_radius_m = active.radiusMeters.toLong(),
                    status = activeDto.status,
                    eta_minutes = active.etaMinutes.toLong(),
                    started_at_epoch_sec = active.startedAtEpochSec,
                    eta_at_epoch_sec = active.etaAtEpochSec,
                    entered_geofence_epoch_sec = null,
                )
                if (stateMachine.state is SafetyState.Idle) {
                    stateMachine.dispatch(SafetyEvent.StartTrip(active))
                    _uiState.update { it.copy(safetyState = stateMachine.state) }
                }
            }
        }
        runCatching { api.getCircleTrips() }.onSuccess { trips ->
            _uiState.update { it.copy(circleTrips = trips) }
        }
        val aggregatedTrips = mutableListOf<CrossCircleTripItem>()
        val circlesSnapshot = _uiState.value.savedCircles
        val currentSession = _uiState.value.session
        if (circlesSnapshot.isNotEmpty()) {
            circlesSnapshot.forEach { account ->
                runCatching {
                    val detail = if (account.circleId == currentSession?.circleId && _uiState.value.circle != null) {
                        _uiState.value.circle!!
                    } else {
                        api.getMyCircleForBearer(account.authToken)
                    }
                    val trips = if (account.circleId == currentSession?.circleId) {
                        _uiState.value.circleTrips
                    } else {
                        api.getCircleTripsForBearer(account.authToken)
                    }
                    trips
                        .filter { it.memberId != account.memberId }
                        .forEach { trip ->
                            val mName = detail.members.firstOrNull { it.id == trip.memberId }?.displayName
                                ?: "Familiar"
                            aggregatedTrips += CrossCircleTripItem(
                                tripId = trip.id,
                                circleId = account.circleId,
                                circleName = account.circleName,
                                memberId = trip.memberId,
                                memberName = mName,
                                destLabel = trip.destLabel,
                                status = trip.status,
                            )
                        }
                }
            }
        }
        _uiState.update { it.copy(allCirclesTrips = aggregatedTrips) }
        runCatching { api.getCircleAlerts() }.onSuccess { alerts ->
            val visible = alerts.filter { it.id !in dismissedAlertIds }
            val newUnread = if (!alertsBootstrapped) {
                seenAlertIds.addAll(visible.map { it.id })
                alertsBootstrapped = true
                0
            } else {
                visible.count { it.id !in seenAlertIds && it.triggeredByMemberId != _uiState.value.session?.memberId }
            }
            _uiState.update { state ->
                state.copy(
                    circleAlerts = visible,
                    unreadAlertsCount = maxOf(state.unreadAlertsCount, newUnread),
                )
            }
        }
    }

    fun rotateInviteCode() {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.rotateInviteCode() }
                .onSuccess { rotated ->
                    syncAllInternal()
                    _uiState.update {
                        it.copy(isLoading = false, infoMessage = "Nuevo código: ${rotated.inviteCode}")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun removeCircleMember(memberId: String) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.deleteCircleMember(memberId) }
                .onSuccess {
                    syncAllInternal()
                    _uiState.update {
                        it.copy(isLoading = false, infoMessage = "Miembro eliminado del círculo")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun updateCircleMemberName(memberId: String, newDisplayName: String) {
        val clean = newDisplayName.trim()
        if (clean.isEmpty()) return
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                api.updateCircleMember(memberId, UpdateMemberDto(displayName = clean))
            }.onSuccess { updated ->
                val curSession = _uiState.value.session
                if (curSession != null && memberId == curSession.memberId) {
                    val updatedSession = curSession.copy(displayName = updated.displayName)
                    val prefs = _uiState.value.preferences
                    queries.upsertSession(
                        circle_id = updatedSession.circleId,
                        circle_name = updatedSession.circleName,
                        member_id = updatedSession.memberId,
                        display_name = updatedSession.displayName,
                        role = updatedSession.role,
                        accessible_mode = if (prefs.accessibleMode) 1L else 0L,
                        sound_enabled = if (prefs.soundEnabled) 1L else 0L,
                    )
                    val updatedCircles = _uiState.value.savedCircles.map { acc ->
                        if (acc.circleId == updatedSession.circleId && acc.memberId == updatedSession.memberId) {
                            acc.copy(displayName = updated.displayName)
                        } else {
                            acc
                        }
                    }
                    saveSavedCircles(updatedCircles)
                    _uiState.update {
                        it.copy(
                            session = updatedSession,
                            savedCircles = updatedCircles,
                        )
                    }
                }
                syncAllInternal()
                _uiState.update {
                    it.copy(isLoading = false, infoMessage = "Nombre actualizado")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun createExternalContact(displayName: String, channelType: String) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                api.createExternalContact(
                    CreateExternalContactDto(
                        displayName = displayName.trim(),
                        channelType = channelType,
                    ),
                )
            }.onSuccess { link ->
                syncAllInternal()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        lastExternalLink = link,
                        infoMessage = "Invitación lista para compartir",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun createPlace(name: String, category: PlaceCategory, point: GeoPoint, radiusMeters: Int) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                api.createPlace(
                    PlaceCreateDto(
                        name = name.trim(),
                        category = category.name,
                        lat = point.lat,
                        lng = point.lng,
                        radiusM = radiusMeters,
                    ),
                )
            }.onSuccess {
                syncAllInternal()
                _uiState.update { it.copy(isLoading = false, infoMessage = "Lugar guardado") }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun updatePlace(
        placeId: String,
        name: String,
        category: PlaceCategory,
        point: GeoPoint,
        radiusMeters: Int,
    ) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val cleanName = name.trim()
            runCatching {
                api.updatePlace(
                    placeId = placeId,
                    dto = PlaceUpdateDto(
                        name = cleanName,
                        category = category.name,
                        lat = point.lat,
                        lng = point.lng,
                        radiusM = radiusMeters,
                    ),
                )
            }.onSuccess { updatedDto ->
                val updatedRoutines = _uiState.value.tripRoutines.map { routine ->
                    if (routine.destPlaceId == placeId) routine.copy(destLabel = updatedDto.name) else routine
                }
                if (updatedRoutines != _uiState.value.tripRoutines) {
                    persistTripRoutines(updatedRoutines)
                    _uiState.update { it.copy(tripRoutines = updatedRoutines) }
                }
                syncAllInternal()
                _uiState.update { it.copy(isLoading = false, infoMessage = "Lugar actualizado") }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun deletePlace(placeId: String) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.deletePlace(placeId) }
                .onSuccess {
                    queries.deletePlaceById(placeId)
                    val remainingRoutines = _uiState.value.tripRoutines.filterNot { it.destPlaceId == placeId }
                    if (remainingRoutines != _uiState.value.tripRoutines) {
                        persistTripRoutines(remainingRoutines)
                        _uiState.update { it.copy(tripRoutines = remainingRoutines) }
                    }
                    syncAllInternal()
                    _uiState.update { it.copy(isLoading = false, infoMessage = "Lugar eliminado") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun isBusyWithTripOrSos(): Boolean = stateMachine.state.shouldTrackLocation

    private fun loadInitialTripRoutines(): List<TripRoutine> {
        val raw = secureStorage.getTripRoutinesJson() ?: return emptyList()
        return runCatching { json.decodeFromString<List<TripRoutine>>(raw) }.getOrDefault(emptyList())
    }

    private fun persistTripRoutines(routines: List<TripRoutine>) {
        secureStorage.saveTripRoutinesJson(json.encodeToString(routines))
        val activeCircleId = _uiState.value.session?.circleId
        if (activeCircleId != null) {
            routineScheduler.syncRoutines(routines.filter { it.circleId == activeCircleId })
        } else {
            routineScheduler.cancelAll()
        }
    }

    fun saveTripRoutine(
        destPlace: Place,
        etaMinutes: Int,
        hour: Int,
        minute: Int,
        repeatMode: RoutineRepeatMode = RoutineRepeatMode.WEEKLY,
        daysOfWeek: Set<Int>,
        intervalDays: Int = 2,
        anchorEpochDay: Long? = null,
    ) {
        val session = _uiState.value.session ?: return
        val cleanDays = daysOfWeek.filter { it in 1..7 }.toSet()
        if (repeatMode == RoutineRepeatMode.WEEKLY && cleanDays.isEmpty()) return
        val routine = TripRoutine(
            id = "rtn-${currentEpochSeconds()}-${destPlace.id.take(6)}",
            circleId = session.circleId,
            destPlaceId = destPlace.id,
            destLabel = destPlace.name,
            etaMinutes = etaMinutes.coerceIn(5, 360),
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            daysOfWeek = cleanDays,
            enabled = true,
            repeatMode = repeatMode,
            intervalDays = intervalDays.coerceIn(2, 30),
            anchorEpochDay = if (repeatMode == RoutineRepeatMode.EVERY_N_DAYS) anchorEpochDay else null,
        )
        val updated = _uiState.value.tripRoutines.upsertRoutine(routine)
        persistTripRoutines(updated)
        _uiState.update {
            it.copy(
                tripRoutines = updated,
                infoMessage = "Rutina guardada (${routine.formattedTime()} · ${routine.formattedDays()})",
            )
        }
    }

    fun toggleTripRoutine(routineId: String, enabled: Boolean) {
        val updated = _uiState.value.tripRoutines.toggleRoutine(routineId, enabled)
        persistTripRoutines(updated)
        _uiState.update { it.copy(tripRoutines = updated) }
    }

    fun deleteTripRoutine(routineId: String) {
        val updated = _uiState.value.tripRoutines.removeRoutine(routineId)
        persistTripRoutines(updated)
        _uiState.update {
            it.copy(
                tripRoutines = updated,
                infoMessage = "Rutina eliminada",
            )
        }
    }

    fun startTripFromRoutine(routineId: String) {
        if (stateMachine.state.shouldTrackLocation) {
            _uiState.update { it.copy(infoMessage = "Ya tenés un viaje o SOS activo") }
            return
        }
        val session = _uiState.value.session ?: return
        val routine = _uiState.value.tripRoutines.firstOrNull {
            it.id == routineId && it.circleId == session.circleId
        } ?: return
        val destPlace = _uiState.value.places.firstOrNull { it.id == routine.destPlaceId }
        if (destPlace == null) {
            _uiState.update {
                it.copy(errorMessage = "El destino '${routine.destLabel}' ya no existe en tus lugares frecuentes")
            }
            return
        }
        val recipientIds = _uiState.value.circle?.members
            ?.filter { it.id != session.memberId }
            ?.map { it.id }
            .orEmpty()
        startTrip(
            originPlaceId = null,
            destPlace = destPlace,
            freeDestLabel = null,
            etaMinutes = routine.etaMinutes,
            recipientIds = recipientIds,
        )
    }

    fun startTrip(
        originPlaceId: String?,
        destPlace: Place?,
        freeDestLabel: String? = null,
        etaMinutes: Int,
        recipientIds: List<String>,
    ) {
        requestRuntimePermissions()
        val isOpen = destPlace == null
        val resolvedLabel = if (isOpen) {
            freeDestLabel?.trim().orEmpty().ifEmpty { "Destino libre" }
        } else {
            destPlace!!.name
        }
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                api.startTrip(
                    TripStartDto(
                        originPlaceId = originPlaceId,
                        destPlaceId = destPlace?.id,
                        destLabel = resolvedLabel,
                        isOpenDestination = isOpen,
                        etaMinutes = etaMinutes.coerceIn(5, 360),
                        recipientMemberIds = recipientIds,
                    ),
                )
            }.onSuccess { dto ->
                val active = dto.toActiveState()
                queries.upsertActiveTrip(
                    id = active.id,
                    dest_label = active.destLabel,
                    dest_lat = active.destination.lat,
                    dest_lng = active.destination.lng,
                    dest_radius_m = if (active.isOpenDestination) 0L else active.radiusMeters.toLong(),
                    status = dto.status,
                    eta_minutes = active.etaMinutes.toLong(),
                    started_at_epoch_sec = active.startedAtEpochSec,
                    eta_at_epoch_sec = active.etaAtEpochSec,
                    entered_geofence_epoch_sec = null,
                )
                val next = stateMachine.dispatch(SafetyEvent.StartTrip(active))
                locationTracker.startTracking(active.id)
                if (!active.isOpenDestination) {
                    geofenceEngine.registerDestination(
                        placeId = active.id,
                        center = active.destination,
                        radiusMeters = active.radiusMeters,
                    )
                }
                val etaText = formatEtaLabel(active.etaMinutes)
                val startBody = if (active.isOpenDestination && active.destLabel == "Destino libre") {
                    "Se avisó a tu círculo que iniciaste un viaje sin destino fijo (ETA $etaText)."
                } else {
                    "Se avisó a tu círculo que iniciaste viaje hacia ${active.destLabel} (ETA $etaText)."
                }
                showLocalStatusBarNotification(
                    title = "Viaje iniciado",
                    body = startBody,
                    isCritical = false,
                    playChime = true,
                )
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        safetyState = next,
                        infoMessage = if (active.isOpenDestination && active.destLabel == "Destino libre") {
                            "Viaje libre iniciado"
                        } else {
                            "Viaje iniciado hacia ${active.destLabel}"
                        },
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun tickEta() {
        val next = stateMachine.dispatch(SafetyEvent.EtaTick(currentEpochSeconds()))
        if (next != _uiState.value.safetyState) {
            _uiState.update { it.copy(safetyState = next) }
        }
    }

    fun markArrivedManually() {
        val current = stateMachine.state
        val trip = when (current) {
            is SafetyState.TripActive -> current.trip
            is SafetyState.TripOverdue -> current.trip
            else -> return
        }
        val lastSample = when (current) {
            is SafetyState.TripActive -> current.lastSample
            is SafetyState.TripOverdue -> current.lastSample
            else -> null
        }
        val battery = when (current) {
            is SafetyState.TripActive -> current.lastBatteryPct
            is SafetyState.TripOverdue -> current.lastBatteryPct
            else -> null
        }
        val next = stateMachine.dispatch(SafetyEvent.ManualMarkArrived(currentEpochSeconds()))
        _uiState.update { it.copy(safetyState = next) }
        scope.launch {
            completeArrival(trip.id, lastSample, battery, trip.destLabel)
        }
    }

    private suspend fun completeArrival(
        tripId: String,
        point: GeoPoint?,
        batteryPct: Int?,
        destLabel: String? = null,
    ) {
        locationTracker.stopTracking()
        geofenceEngine.clearAll()
        queries.clearActiveTrip()

        val dto = TripArriveDto(lat = point?.lat, lng = point?.lng, batteryPct = batteryPct)
        runCatching {
            api.arriveTrip(tripId, dto)
        }.onSuccess {
            val destino = destLabel?.takeIf { it.isNotBlank() } ?: "tu destino"
            showLocalStatusBarNotification(
                title = "Llegaste bien",
                body = "Se avisó a tu círculo que llegaste bien a $destino.",
                isCritical = false,
                playChime = true,
            )
            _uiState.update { it.copy(infoMessage = "Aviso de llegada enviado") }
        }.onFailure {
            val destino = destLabel?.takeIf { it.isNotBlank() } ?: "tu destino"
            showLocalStatusBarNotification(
                title = "Llegada registrada sin red",
                body = "Llegaste a $destino. Se avisará a tu círculo en cuanto vuelva la conexión.",
                isCritical = false,
                playChime = true,
            )
            outbox.enqueue(
                endpoint = "trips/$tripId/arrive",
                payloadJson = json.encodeToString(dto),
                nowEpochSec = currentEpochSeconds(),
            )
            _uiState.update {
                it.copy(
                    pendingOutboxCount = outbox.pendingCount(),
                    infoMessage = "Llegada guardada offline; se enviará al volver la red",
                )
            }
        }
    }

    fun cancelTrip() {
        val current = stateMachine.state
        val tripId = when (current) {
            is SafetyState.TripActive -> current.trip.id
            is SafetyState.TripOverdue -> current.trip.id
            else -> return
        }
        locationTracker.stopTracking()
        geofenceEngine.clearAll()
        queries.clearActiveTrip()
        val next = stateMachine.dispatch(SafetyEvent.CancelTrip)
        _uiState.update { it.copy(safetyState = next, infoMessage = "Viaje cancelado") }

        scope.launch {
            runCatching { api.cancelTrip(tripId) }
        }
    }

    fun startSosCountdown() {
        requestRuntimePermissions()
        val next = stateMachine.dispatch(SafetyEvent.StartSosCountdown(durationSec = 5))
        _uiState.update { it.copy(safetyState = next) }
        val trackingId = (next as? SafetyState.SosCountdown)?.activeTrip?.id ?: "sos-countdown"
        locationTracker.startTracking(trackingId)
        fetchCurrentLocation { pt ->
            if (pt != null) {
                LocationEventBridge.emitSample(
                    DeviceLocationSample(
                        point = pt,
                        accuracyMeters = null,
                        batteryPct = null,
                        epochSec = currentEpochSeconds(),
                    ),
                )
            }
        }
    }

    fun tickSosCountdown() {
        val prev = stateMachine.state
        if (prev !is SafetyState.SosCountdown) return
        val next = stateMachine.dispatch(SafetyEvent.SosCountdownTick(currentEpochSeconds()))
        _uiState.update { it.copy(safetyState = next) }
        if (next is SafetyState.SosActive) {
            triggerActiveSos(next)
        }
    }

    private fun triggerActiveSos(sosState: SafetyState.SosActive) {
        // Modo discreto/silencioso: no reproducir sirena en el teléfono de la víctima
        soundController.stopTone()
        locationTracker.startTracking(sosState.activeTrip?.id ?: "sos-active")
        scope.launch {
            val dto = SosTriggerDto(
                tripId = sosState.activeTrip?.id,
                lat = sosState.lastSample?.lat,
                lng = sosState.lastSample?.lng,
                batteryPct = sosState.lastBatteryPct,
            )
            runCatching { api.triggerSos(dto) }
                .onSuccess {
                    _uiState.update {
                        it.copy(infoMessage = "SOS enviado automáticamente en modo silencioso a tu círculo")
                    }
                }
                .onFailure {
                    outbox.enqueue(
                        endpoint = "sos/trigger",
                        payloadJson = json.encodeToString(dto),
                        nowEpochSec = currentEpochSeconds(),
                    )
                    _uiState.update {
                        it.copy(
                            pendingOutboxCount = outbox.pendingCount(),
                            errorMessage = "Sin red: SOS en cola offline para reintento automático",
                        )
                    }
                }
            if (_uiState.value.preferences.sosAllCircles) {
                val activeCircleId = _uiState.value.session?.circleId
                val activeToken = secureStorage.getAuthToken()
                val extraTokens = _uiState.value.savedCircles
                    .filter { it.circleId != activeCircleId && it.authToken.isNotBlank() && it.authToken != activeToken }
                    .map { it.authToken }
                    .distinct()
                activeSosExtraTokens = extraTokens
                val extraDto = SosTriggerDto(
                    tripId = null,
                    lat = dto.lat,
                    lng = dto.lng,
                    batteryPct = dto.batteryPct,
                )
                extraTokens.forEach { token ->
                    runCatching { api.triggerSosForBearer(token, extraDto) }
                }
            } else {
                activeSosExtraTokens = emptyList()
            }
        }
    }

    fun cancelSosCountdown() {
        val next = stateMachine.dispatch(SafetyEvent.CancelSosCountdown)
        if (!next.shouldTrackLocation) {
            locationTracker.stopTracking()
        }
        _uiState.update { it.copy(safetyState = next) }
    }

    fun cancelActiveSos() {
        soundController.stopTone()
        val prev = stateMachine.state
        val tripId = (prev as? SafetyState.SosActive)?.activeTrip?.id
        val next = stateMachine.dispatch(SafetyEvent.CancelActiveSos)
        if (!next.shouldTrackLocation) {
            locationTracker.stopTracking()
        }
        _uiState.update { it.copy(safetyState = next, infoMessage = "SOS finalizado") }
        val extraTokens = activeSosExtraTokens
        activeSosExtraTokens = emptyList()
        scope.launch {
            runCatching { api.cancelSos(SosCancelDto(tripId = tripId)) }
            extraTokens.forEach { token ->
                runCatching { api.cancelSosForBearer(token, SosCancelDto(tripId = null)) }
            }
        }
    }

    fun updatePreferences(updated: AppPreferences) {
        val session = _uiState.value.session
        if (session != null) {
            queries.upsertSession(
                circle_id = session.circleId,
                circle_name = session.circleName,
                member_id = session.memberId,
                display_name = session.displayName,
                role = session.role,
                accessible_mode = if (updated.accessibleMode) 1L else 0L,
                sound_enabled = if (updated.soundEnabled) 1L else 0L,
            )
            secureStorage.saveSoundEnabled(updated.soundEnabled)
            secureStorage.setSosAllCirclesEnabled(updated.sosAllCircles)
            scope.launch {
                runCatching {
                    api.updateMyDevice(UpdateDeviceDto(soundEnabled = updated.soundEnabled))
                }
            }
        }
        _uiState.update { it.copy(preferences = updated) }
    }

    fun flushOutboxNow() {
        scope.launch {
            val sent = outbox.flushPending()
            val remaining = outbox.pendingCount()
            _uiState.update {
                it.copy(
                    pendingOutboxCount = remaining,
                    infoMessage = if (sent > 0) "Sincronizados $sent evento(s) pendientes" else it.infoMessage,
                )
            }
        }
    }

    fun clearPendingOutbox() {
        outbox.clearAll()
        _uiState.update {
            it.copy(
                pendingOutboxCount = 0,
                infoMessage = "Avisos pendientes descartados",
            )
        }
    }

    private fun loadInitialSavedCircles(): List<SavedCircleAccount> {
        val rawJson = secureStorage.getSavedCirclesJson() ?: return emptyList()
        return runCatching { json.decodeFromString<List<SavedCircleAccount>>(rawJson) }
            .getOrDefault(emptyList())
    }

    private fun saveSavedCircles(circles: List<SavedCircleAccount>) {
        secureStorage.saveSavedCirclesJson(json.encodeToString(circles))
    }

    private fun loadInitialEmergencyContacts(): List<EmergencyContact> {
        val rawJson = secureStorage.getEmergencyContactsJson()
        if (!rawJson.isNullOrBlank()) {
            val decoded = runCatching { json.decodeFromString<List<EmergencyContact>>(rawJson) }.getOrNull()
            if (decoded != null) return decoded
        }
        val (legacyName, legacyPhone) = secureStorage.getEmergencyContact()
        val legacy = EmergencyContact(name = legacyName, phone = legacyPhone)
        return if (legacy.isConfigured) {
            val migrated = listOf(legacy)
            secureStorage.saveEmergencyContactsJson(json.encodeToString(migrated))
            migrated
        } else {
            emptyList()
        }
    }

    fun addEmergencyContact(name: String, phone: String) {
        val updated = _uiState.value.emergencyContacts.upsertContact(
            EmergencyContact(name = name, phone = phone),
        )
        secureStorage.saveEmergencyContactsJson(json.encodeToString(updated))
        _uiState.update {
            it.copy(
                emergencyContacts = updated,
                infoMessage = "Contacto de emergencia guardado",
            )
        }
    }

    fun removeEmergencyContact(phoneDigits: String) {
        val updated = _uiState.value.emergencyContacts.removeContact(phoneDigits)
        secureStorage.saveEmergencyContactsJson(json.encodeToString(updated))
        _uiState.update {
            it.copy(
                emergencyContacts = updated,
                infoMessage = "Contacto de emergencia eliminado",
            )
        }
    }

    fun dialEmergencyContact(contact: EmergencyContact) {
        if (contact.isConfigured) {
            emergencyDialer.dial(contact.phone)
        }
    }

    fun shareTextOnWhatsApp(message: String) {
        whatsAppShare.shareText(message)
    }

    fun shareTextToPhoneOnWhatsApp(phoneDigits: String?, message: String) {
        whatsAppShare.shareTextToPhone(phoneDigits, message)
    }

    fun shareCurrentTripOnWhatsApp() {
        val name = _uiState.value.session?.displayName ?: "Yo"
        val circleName = _uiState.value.session?.circleName ?: "Familia Segura"
        val msg = when (val st = _uiState.value.safetyState) {
            is SafetyState.TripActive -> {
                val loc = st.lastSample?.let {
                    " Ubicación actual: https://www.google.com/maps/search/?api=1&query=${it.lat},${it.lng}"
                } ?: ""
                val etaText = formatEtaLabel(st.trip.etaMinutes)
                if (st.trip.isOpenDestination && st.trip.destLabel == "Destino libre") {
                    "[Familia Segura] Hola, soy $name ($circleName). Salí en viaje libre (ETA $etaText).$loc"
                } else {
                    "[Familia Segura] Hola, soy $name ($circleName). Salí hacia ${st.trip.destLabel} (ETA $etaText).$loc"
                }
            }

            is SafetyState.TripOverdue -> {
                if (st.trip.isOpenDestination && st.trip.destLabel == "Destino libre") {
                    "[Familia Segura] Hola, soy $name ($circleName). Mi viaje libre superó el tiempo estimado."
                } else {
                    "[Familia Segura] Hola, soy $name ($circleName). Mi viaje hacia ${st.trip.destLabel} superó el tiempo estimado."
                }
            }

            is SafetyState.TripArrived -> {
                val loc = st.arrivedPoint?.let {
                    " Ubicación: https://www.google.com/maps/search/?api=1&query=${it.lat},${it.lng}"
                } ?: ""
                if (st.wasOpenDestination && st.destLabel == "Destino libre") {
                    "[Familia Segura] Hola, soy $name ($circleName). ¡Ya llegué bien!$loc"
                } else {
                    "[Familia Segura] Hola, soy $name ($circleName). ¡Ya llegué bien a ${st.destLabel}!$loc"
                }
            }
            else -> "[Familia Segura] Hola, soy $name ($circleName)."
        }
        whatsAppShare.shareText(msg)
    }

    fun shareSosOnWhatsApp(target: EmergencyContact? = null) {
        val name = _uiState.value.session?.displayName ?: "Familiar"
        val circleName = _uiState.value.session?.circleName ?: "Familia Segura"
        val sample = when (val st = _uiState.value.safetyState) {
            is SafetyState.SosActive -> st.lastSample
            is SafetyState.SosCountdown -> st.lastSample
            else -> null
        }
        val loc = sample?.let {
            " Cómo llegar: https://www.google.com/maps/dir/?api=1&destination=${it.lat},${it.lng}"
        } ?: ""
        val message = "[Familia Segura] ¡ALERTA SOS! Soy $name ($circleName), necesito ayuda urgente.$loc"
        if (target == null) {
            whatsAppShare.shareText(message)
        } else {
            whatsAppShare.shareTextToPhone(
                phoneDigits = target.phoneDigits(),
                message = message,
            )
        }
    }

    fun logout() {
        soundController.stopTone()
        locationTracker.stopTracking()
        geofenceEngine.clearAll()
        routineScheduler.cancelAll()
        secureStorage.clear()
        queries.clearActiveTrip()
        queries.clearPlaces()
        queries.clearSession()
        stateMachine.dispatch(SafetyEvent.CancelTrip)
        _uiState.update {
            AppUiState(
                serverBaseUrl = if (it.isAdminMode) it.serverBaseUrl else ApiClient.DEFAULT_BASE_URL,
                preferences = it.preferences,
                isAdminMode = it.isAdminMode,
            )
        }
    }

    private fun PlaceDto.toDomain(): Place = Place(
        id = id,
        name = name,
        category = runCatching { PlaceCategory.valueOf(category) }.getOrDefault(PlaceCategory.OTHER),
        location = GeoPoint(lat, lng),
        radiusMeters = radiusM,
    )

    private fun TripDto.toActiveState(): ActiveTripState {
        val startSec = parseIsoEpoch(startedAt) ?: currentEpochSeconds()
        val etaSec = parseIsoEpoch(etaAt) ?: (startSec + etaMinutes * 60L)
        return ActiveTripState(
            id = id,
            destLabel = destLabel,
            destination = GeoPoint(destLat, destLng),
            radiusMeters = destRadiusM,
            etaMinutes = etaMinutes,
            startedAtEpochSec = startSec,
            etaAtEpochSec = etaSec,
            recipientIds = recipientIds,
            isOpenDestination = isOpenDestination || destRadiusM <= 0,
        )
    }

    private fun parseIsoEpoch(value: String): Long? =
        runCatching { Instant.parse(value).epochSeconds }.getOrNull()

    private fun readableError(err: Throwable): String {
        return when (err) {
            is ApiException -> err.message
            else -> err.message ?: "Error de conexión"
        }
    }
}

object SafetyRepositoryHolder {
    private var instance: SafetyRepository? = null

    fun getInstance(): SafetyRepository {
        val current = instance
        if (current != null) return current
        return SafetyRepository(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        ).also { instance = it }
    }

    fun ensureInitialized() {
        getInstance()
    }
}
