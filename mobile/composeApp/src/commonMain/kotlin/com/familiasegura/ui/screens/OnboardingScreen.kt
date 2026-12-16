package com.familiasegura.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import com.familiasegura.AppBuildConfig
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.domain.model.extractInviteCode
import com.familiasegura.platform.currentEpochSeconds
import com.familiasegura.ui.components.AdminPinDialog
import com.familiasegura.ui.components.BrandShieldLogo
import com.familiasegura.ui.theme.EmeraldDark
import com.familiasegura.ui.theme.EmeraldLight
import com.familiasegura.ui.theme.EmeraldPrimary
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaOnboardingTextFieldColors
import com.familiasegura.ui.theme.familiaTextFieldColors

@Composable
fun OnboardingScreen(
    state: AppUiState,
    onCreateCircle: (circleName: String, displayName: String) -> Unit,
    onJoinCircle: (inviteCode: String, displayName: String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onTestHealth: () -> Unit,
    onUnlockAdminMode: (String) -> Boolean,
    initialInviteCode: String? = null,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp
    val clipboard = LocalClipboardManager.current

    var showWelcome by remember { mutableStateOf(initialInviteCode == null) }
    var createMode by remember { mutableStateOf(initialInviteCode == null) }
    var circleName by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf(initialInviteCode.orEmpty()) }
    var showServerConfig by remember { mutableStateOf(false) }
    var serverUrlDraft by remember(state.serverBaseUrl) { mutableStateOf(state.serverBaseUrl) }
    var headerTapCount by remember { mutableIntStateOf(0) }
    var lastTapEpochSec by remember { mutableStateOf(0L) }
    var showAdminPinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialInviteCode) {
        if (!initialInviteCode.isNullOrBlank()) {
            showWelcome = false
            createMode = false
            inviteCode = extractInviteCode(initialInviteCode)
        }
    }

    if (showWelcome) {
        WelcomeStage(
            btnHeight = btnHeight,
            onStart = { showWelcome = false },
            modifier = modifier,
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EmeraldPrimary)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = if (AppBuildConfig.IS_BETA && !state.isAdminMode) {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    val now = currentEpochSeconds()
                    headerTapCount = if (now - lastTapEpochSec > 3L) 1 else headerTapCount + 1
                    lastTapEpochSec = now
                    if (headerTapCount >= 7) {
                        headerTapCount = 0
                        showAdminPinDialog = true
                    }
                }
            } else {
                Modifier
            },
        ) {
            BrandShieldLogo(size = 44.dp, inverted = true)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    AppBuildConfig.APP_DISPLAY_NAME,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                )
                Text(
                    "Sin contraseñas",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD4F2E7),
                )
            }
            TextButton(onClick = { showWelcome = true }) {
                Text("Volver", color = Color.White)
            }
        }

        val chipColors = FilterChipDefaults.filterChipColors(
            containerColor = EmeraldDark.copy(alpha = 0.45f),
            labelColor = Color.White,
            selectedContainerColor = Color.White,
            selectedLabelColor = EmeraldDark,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = createMode,
                onClick = { createMode = true },
                colors = chipColors,
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = createMode,
                    borderColor = Color.White.copy(alpha = 0.75f),
                    selectedBorderColor = Color.White,
                ),
                label = { Text("Crear círculo") },
            )
            FilterChip(
                selected = !createMode,
                onClick = { createMode = false },
                colors = chipColors,
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = !createMode,
                    borderColor = Color.White.copy(alpha = 0.75f),
                    selectedBorderColor = Color.White,
                ),
                label = { Text("Unirme con código") },
            )
        }

        if (state.errorMessage != null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    state.errorMessage,
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        val onboardingFieldColors = familiaOnboardingTextFieldColors()
        val fieldColors = familiaTextFieldColors()
        if (createMode) {
            OutlinedTextField(
                value = circleName,
                onValueChange = { circleName = it },
                label = { Text("Nombre de la familia / círculo") },
                placeholder = { Text("Ej: Familia Gómez") },
                colors = onboardingFieldColors,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            OutlinedTextField(
                value = inviteCode,
                onValueChange = { inviteCode = extractInviteCode(it) },
                label = { Text("Código de invitación (6 caracteres)") },
                placeholder = { Text("Ej: A7K9M2 (podés pegar el mensaje completo)") },
                colors = onboardingFieldColors,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    if (clip.isNotBlank()) {
                        inviteCode = extractInviteCode(clip)
                    }
                },
            ) {
                Text("Pegar código desde portapapeles", color = Color(0xFFD4F2E7))
            }
        }

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text("Tu nombre") },
            placeholder = { Text("Ej: Rubén") },
            colors = onboardingFieldColors,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                if (createMode) {
                    onCreateCircle(circleName, displayName)
                } else {
                    onJoinCircle(inviteCode, displayName)
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = EmeraldDark,
                disabledContainerColor = Color.White.copy(alpha = 0.28f),
                disabledContentColor = Color.White.copy(alpha = 0.75f),
            ),
            enabled = !state.isLoading && displayName.isNotBlank() &&
                (if (createMode) circleName.isNotBlank() else inviteCode.trim().length == 6),
            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.padding(4.dp), color = EmeraldDark)
            } else {
                Text(if (createMode) "Crear Círculo Familiar" else "Unirme al Círculo")
            }
        }

        if (AppBuildConfig.IS_BETA && state.isAdminMode) {
            TextButton(onClick = { showServerConfig = !showServerConfig }) {
                Text(
                    if (showServerConfig) "Ocultar configuración de servidor" else "Servidor (avanzado)",
                    color = Color(0xFFD4F2E7),
                )
            }

            if (showServerConfig) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = serverUrlDraft,
                            onValueChange = { serverUrlDraft = it },
                            label = { Text("URL base API (/api/familia/)") },
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onSaveServerUrl(serverUrlDraft) }) {
                                Text("Guardar URL")
                            }
                            OutlinedButton(onClick = {
                                onSaveServerUrl(serverUrlDraft)
                                onTestHealth()
                            }) {
                                Text("Probar /health")
                            }
                        }
                        if (state.healthSummary != null) {
                            Text(state.healthSummary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    if (showAdminPinDialog && AppBuildConfig.IS_BETA) {
        AdminPinDialog(
            onVerifyPin = onUnlockAdminMode,
            onDismiss = { showAdminPinDialog = false },
        )
    }
}

@Composable
private fun WelcomeStage(
    btnHeight: androidx.compose.ui.unit.Dp,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EmeraldPrimary)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(EmeraldDark, EmeraldPrimary, EmeraldLight),
                    ),
                )
                .padding(horizontal = 24.dp, vertical = 36.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BrandShieldLogo(size = 96.dp, inverted = true)
                Text(
                    AppBuildConfig.APP_DISPLAY_NAME,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                )
                Text(
                    "Tranquilidad familiar sin rastreo continuo",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFD4F2E7),
                )
            }
        }

        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WelcomePillarCard(
                icon = Icons.Default.Lock,
                title = "Privacidad real",
                description = "GPS activo únicamente durante un trayecto o una alerta SOS.",
            )
            WelcomePillarCard(
                icon = Icons.Default.Place,
                title = "Llegada automática",
                description = "Avisa \"Llegué bien\" al permanecer 2–3 minutos en tu destino.",
            )
            WelcomePillarCard(
                icon = Icons.Default.NotificationsActive,
                title = "Para toda la familia",
                description = "App nativa, Web Push compartible por WhatsApp, Telegram y SOS en 5 s.",
            )

            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onStart,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = EmeraldDark,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
            ) {
                Text("Empezar")
            }
        }
    }
}

@Composable
private fun WelcomePillarCard(
    icon: ImageVector,
    title: String,
    description: String,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
