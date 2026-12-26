package com.familiasegura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.familiasegura.AppBuildConfig
import com.familiasegura.ads.isAdBlockerActivePlatform
import com.familiasegura.data.repo.SafetyRepositoryHolder
import com.familiasegura.domain.model.EmergencyContact
import com.familiasegura.domain.trip.SafetyState
import com.familiasegura.platform.InviteDeepLinkBridge
import com.familiasegura.platform.NotificationBridge
import com.familiasegura.platform.RoutineActionBridge
import com.familiasegura.platform.SosLaunchBridge
import com.familiasegura.ui.components.AdBannerSlot
import com.familiasegura.ui.components.BrandShieldLogo
import com.familiasegura.ui.components.TutorialDialog
import com.familiasegura.ui.screens.AboutScreen
import com.familiasegura.ui.screens.CircleScreen
import com.familiasegura.ui.screens.HomeTripScreen
import com.familiasegura.ui.screens.NotificationsScreen
import com.familiasegura.ui.screens.OnboardingScreen
import com.familiasegura.ui.screens.PlacesScreen
import com.familiasegura.ui.screens.SettingsScreen
import com.familiasegura.ui.theme.EmeraldPrimary
import com.familiasegura.ui.theme.FamiliaSeguraTheme
import kotlinx.coroutines.delay

private enum class MainTab(val label: String) {
    HOME("Viaje"),
    PLACES("Lugares"),
    CIRCLE("Círculo"),
    SETTINGS("Ajustes"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val repository = remember { SafetyRepositoryHolder.getInstance() }
    val state by repository.uiState.collectAsState()
    val widgetSosTrigger by SosLaunchBridge.trigger.collectAsState()
    val openNotificationsTrigger by NotificationBridge.openNotifications.collectAsState()
    val pendingInviteCode by InviteDeepLinkBridge.pendingCode.collectAsState()
    val pendingRoutine by RoutineActionBridge.pending.collectAsState()
    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var showAbout by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var onboardingInviteCode by remember { mutableStateOf<String?>(null) }
    var circlePendingJoinCode by remember { mutableStateOf<String?>(null) }
    var showSplash by remember { mutableStateOf(true) }
    var isAdBlockerDetected by remember { mutableStateOf(false) }
    var adBlockerNoticeDismissed by remember { mutableStateOf(false) }
    var adBlockerRecheckTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(AppBuildConfig.ADS_ENABLED, adBlockerRecheckTick) {
        if (!AppBuildConfig.ADS_ENABLED) {
            isAdBlockerDetected = false
        } else {
            isAdBlockerDetected = isAdBlockerActivePlatform()
        }
    }

    LaunchedEffect(Unit) {
        delay(700L)
        showSplash = false
    }

    LaunchedEffect(pendingInviteCode, state.session) {
        if (!pendingInviteCode.isNullOrBlank()) {
            val code = pendingInviteCode!!
            InviteDeepLinkBridge.consumeCode()
            showSplash = false
            if (state.session == null) {
                onboardingInviteCode = code
            } else {
                showAbout = false
                showNotifications = false
                selectedTab = MainTab.CIRCLE
                circlePendingJoinCode = code
            }
        }
    }

    LaunchedEffect(openNotificationsTrigger, state.session) {
        if (openNotificationsTrigger) {
            NotificationBridge.consumeOpenNotifications()
            if (state.session != null) {
                showSplash = false
                showAbout = false
                showNotifications = true
                repository.refreshNotifications()
                repository.markNotificationsRead()
            }
        }
    }

    LaunchedEffect(widgetSosTrigger, state.session) {
        if (widgetSosTrigger) {
            showSplash = false
            if (state.session != null) {
                SosLaunchBridge.consumeSosLaunch()
                repository.startSosCountdown()
            } else {
                SosLaunchBridge.consumeSosLaunch()
            }
        }
    }

    LaunchedEffect(pendingRoutine, state.session) {
        val pending = pendingRoutine
        if (pending != null && state.session != null) {
            RoutineActionBridge.consume()
            showSplash = false
            showAbout = false
            showNotifications = false
            selectedTab = MainTab.HOME
            repository.startTripFromRoutine(pending.routineId)
        }
    }

    LaunchedEffect(state.safetyState) {
        when (state.safetyState) {
            is SafetyState.SosCountdown -> {
                delay(1000L)
                repository.tickSosCountdown()
            }

            is SafetyState.TripActive -> {
                delay(15_000L)
                repository.tickEta()
            }

            else -> Unit
        }
    }

    FamiliaSeguraTheme(accessibleMode = state.preferences.accessibleMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            if (showSplash) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EmeraldPrimary),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        BrandShieldLogo(size = 96.dp, inverted = true)
                        Text(
                            AppBuildConfig.APP_DISPLAY_NAME,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                        )
                    }
                }
                return@Surface
            }

            if (state.session == null) {
                OnboardingScreen(
                    state = state,
                    onCreateCircle = { circleName, displayName ->
                        onboardingInviteCode = null
                        repository.createCircle(circleName, displayName)
                    },
                    onJoinCircle = { code, displayName ->
                        onboardingInviteCode = null
                        repository.joinCircle(code, displayName)
                    },
                    onSaveServerUrl = { repository.updateServerUrl(it) },
                    onTestHealth = { repository.testHealth() },
                    onUnlockAdminMode = { repository.unlockAdminMode(it) },
                    initialInviteCode = onboardingInviteCode,
                )
                return@Surface
            }

            val btnMinHeight = if (state.preferences.accessibleMode) 64.dp else 48.dp

            Scaffold(
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = Color.White,
                            actionIconContentColor = Color.White,
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                BrandShieldLogo(size = 28.dp, inverted = true)
                                Text(state.session?.circleName ?: AppBuildConfig.APP_DISPLAY_NAME)
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    val opening = !showNotifications
                                    showNotifications = opening
                                    showAbout = false
                                    if (opening) {
                                        repository.refreshNotifications()
                                        repository.markNotificationsRead()
                                    }
                                },
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (state.unreadAlertsCount > 0) {
                                            Badge {
                                                Text(state.unreadAlertsCount.coerceAtMost(99).toString())
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "Notificaciones",
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    showNotifications = false
                                    showAbout = !showAbout
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Acerca de",
                                )
                            }
                            IconButton(
                                onClick = {
                                    repository.updatePreferences(
                                        state.preferences.copy(soundEnabled = !state.preferences.soundEnabled),
                                    )
                                },
                            ) {
                                Icon(
                                    imageVector = if (state.preferences.soundEnabled) {
                                        Icons.Default.NotificationsActive
                                    } else {
                                        Icons.Default.NotificationsOff
                                    },
                                    contentDescription = "Alternar sonido",
                                )
                            }
                        },
                    )
                },
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = !showAbout && !showNotifications && selectedTab == MainTab.HOME,
                            onClick = {
                                showAbout = false
                                showNotifications = false
                                selectedTab = MainTab.HOME
                            },
                            icon = { Icon(Icons.Default.Home, contentDescription = null) },
                            label = { Text(MainTab.HOME.label) },
                        )
                        NavigationBarItem(
                            selected = !showAbout && !showNotifications && selectedTab == MainTab.PLACES,
                            onClick = {
                                showAbout = false
                                showNotifications = false
                                selectedTab = MainTab.PLACES
                            },
                            icon = { Icon(Icons.Default.Place, contentDescription = null) },
                            label = { Text(MainTab.PLACES.label) },
                        )
                        NavigationBarItem(
                            selected = !showAbout && !showNotifications && selectedTab == MainTab.CIRCLE,
                            onClick = {
                                showAbout = false
                                showNotifications = false
                                selectedTab = MainTab.CIRCLE
                            },
                            icon = { Icon(Icons.Default.Group, contentDescription = null) },
                            label = { Text(MainTab.CIRCLE.label) },
                        )
                        NavigationBarItem(
                            selected = !showAbout && !showNotifications && selectedTab == MainTab.SETTINGS,
                            onClick = {
                                showAbout = false
                                showNotifications = false
                                selectedTab = MainTab.SETTINGS
                            },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text(MainTab.SETTINGS.label) },
                        )
                    }
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val sosTargetLabel = if (state.preferences.sosAllCircles && state.savedCircles.size > 1) {
                        "todos tus círculos (${state.savedCircles.size})"
                    } else {
                        state.session?.circleName ?: "tu círculo"
                    }
                    SosBanner(
                        safetyState = state.safetyState,
                        sosTargetLabel = sosTargetLabel,
                        emergencyContacts = state.emergencyContacts,
                        minHeightDp = btnMinHeight.value,
                        onStartSos = { repository.startSosCountdown() },
                        onCancelCountdown = { repository.cancelSosCountdown() },
                        onCancelActiveSos = { repository.cancelActiveSos() },
                        onShareSosWhatsApp = { repository.shareSosOnWhatsApp(it) },
                        onDialEmergency = { repository.dialEmergencyContact(it) },
                    )

                    val errorMsg = state.errorMessage
                    if (errorMsg != null) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(errorMsg, color = MaterialTheme.colorScheme.onErrorContainer)
                                TextButton(onClick = { repository.clearMessages() }) {
                                    Text("Cerrar")
                                }
                            }
                        }
                    }

                    if (showNotifications) {
                        NotificationsScreen(
                            state = state,
                            onRefresh = {
                                repository.refreshNotifications()
                                repository.markNotificationsRead()
                            },
                            onDismissAlert = { alertId -> repository.dismissAlert(alertId) },
                            onClearAll = { repository.clearReadNotifications() },
                            onAckAlert = { alertId -> repository.ackSosAlert(alertId) },
                            onBack = { showNotifications = false },
                            modifier = Modifier.weight(1f),
                        )
                    } else if (showAbout) {
                        AboutScreen(
                            isAdminMode = state.isAdminMode,
                            onUnlockAdminMode = { repository.unlockAdminMode(it) },
                            onDisableAdminMode = { repository.lockAdminMode() },
                            onOpenTutorial = { repository.openTutorial() },
                            onBack = { showAbout = false },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        when (selectedTab) {
                            MainTab.HOME -> HomeTripScreen(
                                state = state,
                                onStartTrip = { originId, dest, freeLabel, eta, recipients ->
                                    repository.startTrip(originId, dest, freeLabel, eta, recipients)
                                },
                                onSaveArrivedPlace = { name, cat, pt, radius ->
                                    repository.createPlace(name, cat, pt, radius)
                                },
                                onMarkArrived = { repository.markArrivedManually() },
                                onCancelTrip = { repository.cancelTrip() },
                                onShareTripWhatsApp = { repository.shareCurrentTripOnWhatsApp() },
                                onSwitchCircle = { repository.switchCircle(it) },
                                onGoToPlaces = { selectedTab = MainTab.PLACES },
                                modifier = Modifier.weight(1f),
                            )

                            MainTab.PLACES -> PlacesScreen(
                                state = state,
                                onCreatePlace = { name, cat, pt, radius ->
                                    repository.createPlace(name, cat, pt, radius)
                                },
                                onUpdatePlace = { placeId, name, cat, pt, radius ->
                                    repository.updatePlace(placeId, name, cat, pt, radius)
                                },
                                onDeletePlace = { repository.deletePlace(it) },
                                modifier = Modifier.weight(1f),
                            )

                            MainTab.CIRCLE -> CircleScreen(
                                state = state,
                                onRotateCode = { repository.rotateInviteCode() },
                                onCreateExternalContact = { name, channel ->
                                    repository.createExternalContact(name, channel)
                                },
                                onRemoveMember = { memberId ->
                                    repository.removeCircleMember(memberId)
                                },
                                onRenameMember = { memberId, newName ->
                                    repository.updateCircleMemberName(memberId, newName)
                                },
                                onSwitchCircle = { circleId ->
                                    repository.switchCircle(circleId)
                                },
                                onCreateAnotherCircle = { circleName, displayName ->
                                    repository.createCircle(circleName, displayName)
                                },
                                onJoinAnotherCircle = { code, displayName ->
                                    repository.joinCircle(code, displayName)
                                },
                                onLeaveLocalCircle = { circleId ->
                                    repository.leaveLocalCircle(circleId)
                                },
                                onShareWhatsApp = { phoneDigits, msg ->
                                    repository.shareTextToPhoneOnWhatsApp(phoneDigits, msg)
                                },
                                onRefreshCircle = { repository.refreshCircle() },
                                pendingJoinCode = circlePendingJoinCode,
                                onConsumePendingJoinCode = { circlePendingJoinCode = null },
                                modifier = Modifier.weight(1f),
                            )

                            MainTab.SETTINGS -> SettingsScreen(
                                state = state,
                                onPreferencesChanged = { repository.updatePreferences(it) },
                                onAddEmergencyContact = { name, phone ->
                                    repository.addEmergencyContact(name, phone)
                                },
                                onRemoveEmergencyContact = { phoneDigits ->
                                    repository.removeEmergencyContact(phoneDigits)
                                },
                                onSaveServerUrl = { repository.updateServerUrl(it) },
                                onTestHealth = { repository.testHealth() },
                                onFlushOutbox = { repository.flushOutboxNow() },
                                onClearOutbox = { repository.clearPendingOutbox() },
                                onDisableAdminMode = { repository.lockAdminMode() },
                                onSaveTripRoutine = { dest, eta, hour, minute, mode, days, intervalDays, anchorEpochDay ->
                                    repository.saveTripRoutine(
                                        destPlace = dest,
                                        etaMinutes = eta,
                                        hour = hour,
                                        minute = minute,
                                        repeatMode = mode,
                                        daysOfWeek = days,
                                        intervalDays = intervalDays,
                                        anchorEpochDay = anchorEpochDay,
                                    )
                                },
                                onToggleTripRoutine = { id, enabled ->
                                    repository.toggleTripRoutine(id, enabled)
                                },
                                onDeleteTripRoutine = { id ->
                                    repository.deleteTripRoutine(id)
                                },
                                onGoToPlaces = { selectedTab = MainTab.PLACES },
                                onOpenTutorial = { repository.openTutorial() },
                                onOpenAbout = { showAbout = true },
                                onLogout = { repository.logout() },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    val isEmergencyActive =
                        state.safetyState is SafetyState.SosCountdown ||
                            state.safetyState is SafetyState.SosActive
                    if (AppBuildConfig.ADS_ENABLED &&
                        isAdBlockerDetected &&
                        !adBlockerNoticeDismissed &&
                        !isEmergencyActive &&
                        !showNotifications
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFFFFF8E1),
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = Color(0xFFF57F17),
                                    )
                                    Text(
                                        text = "Bloqueador de anuncios detectado",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF5D4037),
                                    )
                                }
                                Text(
                                    text = "Familia Segura se mantiene gratuita con banners no intrusivos. Tu botón SOS y tus viajes siguen funcionando con normalidad.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF5D4037),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(onClick = { adBlockerRecheckTick++ }) {
                                        Text("Reintentar")
                                    }
                                    TextButton(onClick = { adBlockerNoticeDismissed = true }) {
                                        Text("Entendido")
                                    }
                                }
                            }
                        }
                    }
                    AdBannerSlot(hidden = isEmergencyActive || showNotifications)
                }
            }

            if (state.showTutorial) {
                TutorialDialog(
                    onDismiss = { repository.completeTutorial() },
                )
            }

            val updateRelease = state.availableUpdate
            if (updateRelease != null) {
                val uriHandler = LocalUriHandler.current
                val changelogItems = updateRelease.changelog.map { it.trim() }.filter { it.isNotEmpty() }
                AlertDialog(
                    onDismissRequest = { repository.dismissAvailableUpdate() },
                    title = { Text("Nueva versión disponible") },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = buildString {
                                    append("Ya está disponible la versión ${updateRelease.versionName} (Build ${updateRelease.versionCode}) de ${AppBuildConfig.APP_DISPLAY_NAME}.")
                                    if (changelogItems.isEmpty()) {
                                        append(" Descargala para obtener las últimas mejoras.")
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (changelogItems.isNotEmpty()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "Novedades",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        changelogItems.forEach { item ->
                                            Text(
                                                text = "• $item",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VerifiedUser,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = "Aviso sobre Google Play Protect",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                    Text(
                                        text = "Al instalar desde descarga directa, Android puede mostrar un escaneo o alerta de Google Play Protect. Es completamente normal al no descargarse desde Play Store: tocá \"Analizar app\" o \"Instalar de todas formas\" con tranquilidad, es la versión oficial y segura de Familia Segura.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                runCatching { uriHandler.openUri(updateRelease.downloadUrl) }
                                repository.dismissAvailableUpdate()
                            },
                        ) {
                            Text("Descargar")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { repository.dismissAvailableUpdate() }) {
                            Text("Más tarde")
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SosBanner(
    safetyState: SafetyState,
    sosTargetLabel: String,
    emergencyContacts: List<EmergencyContact>,
    minHeightDp: Float,
    onStartSos: () -> Unit,
    onCancelCountdown: () -> Unit,
    onCancelActiveSos: () -> Unit,
    onShareSosWhatsApp: (EmergencyContact?) -> Unit,
    onDialEmergency: (EmergencyContact) -> Unit,
) {
    val btnShape = RoundedCornerShape(16.dp)
    when (safetyState) {
        is SafetyState.SosCountdown -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "SOS silencioso en ${safetyState.remainingSec} s → $sosTargetLabel",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    LinearProgressIndicator(
                        progress = { (safetyState.remainingSec / 5f).coerceIn(0f, 1f) },
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = onCancelCountdown,
                        shape = btnShape,
                        modifier = Modifier.fillMaxWidth().heightIn(min = minHeightDp.dp),
                    ) {
                        Text("CANCELAR SOS")
                    }
                }
            }
        }

        is SafetyState.SosActive -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "SOS ACTIVO (modo silencioso) — Aviso enviado a $sosTargetLabel",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onError,
                    )
                    OutlinedButton(
                        onClick = { onShareSosWhatsApp(null) },
                        shape = btnShape,
                        modifier = Modifier.fillMaxWidth().heightIn(min = minHeightDp.dp),
                    ) {
                        Text(
                            "Avisar por WhatsApp (chats o grupo)",
                            color = MaterialTheme.colorScheme.onError,
                        )
                    }
                    val configuredContacts = emergencyContacts.filter { it.isConfigured }
                    if (configuredContacts.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            configuredContacts.forEach { contact ->
                                OutlinedButton(
                                    onClick = { onDialEmergency(contact) },
                                    shape = btnShape,
                                    modifier = Modifier.heightIn(min = minHeightDp.dp),
                                ) {
                                    Text(
                                        "Llamar a ${contact.name}",
                                        color = MaterialTheme.colorScheme.onError,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            "Tip: agregá contactos de emergencia en Ajustes para llamarlos en un toque.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onError,
                        )
                    }
                    OutlinedButton(
                        onClick = onCancelActiveSos,
                        shape = btnShape,
                        modifier = Modifier.fillMaxWidth().heightIn(min = minHeightDp.dp),
                    ) {
                        Text("Finalizar SOS", color = MaterialTheme.colorScheme.onError)
                    }
                }
            }
        }

        else -> {
            Button(
                onClick = onStartSos,
                shape = btnShape,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().heightIn(min = minHeightDp.dp),
            ) {
                Icon(Icons.Default.Warning, contentDescription = null)
                Spacer(modifier = Modifier.padding(4.dp))
                Text("BOTÓN SOS (cuenta regresiva 5s)")
            }
        }
    }
}
