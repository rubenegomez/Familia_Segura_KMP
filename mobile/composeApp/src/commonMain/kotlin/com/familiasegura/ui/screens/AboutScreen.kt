package com.familiasegura.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.familiasegura.AppBuildConfig
import com.familiasegura.platform.currentEpochSeconds
import com.familiasegura.ui.components.AdminPinDialog
import com.familiasegura.ui.components.BrandShieldLogo
import com.familiasegura.ui.theme.LocalAccessibleMode
import kotlinx.coroutines.delay

private data class AboutLicenseInfo(
    val name: String,
    val author: String,
    val license: String,
)

@Composable
fun AboutScreen(
    isAdminMode: Boolean,
    onUnlockAdminMode: (String) -> Boolean,
    onDisableAdminMode: () -> Unit,
    onOpenTutorial: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp
    val uriHandler = LocalUriHandler.current
    val openUrl: (String) -> Unit = { url -> runCatching { uriHandler.openUri(url) } }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastTapEpochSec by remember { mutableStateOf(0L) }
    var showPinDialog by remember { mutableStateOf(false) }
    val versionInteractionSource = remember { MutableInteractionSource() }

    LaunchedEffect(isAdminMode) {
        if (isAdminMode) versionTapCount = 0
    }

    LaunchedEffect(versionTapCount, lastTapEpochSec) {
        if (versionTapCount > 0) {
            delay(3_200L)
            versionTapCount = 0
        }
    }

    val libraries = listOf(
        AboutLicenseInfo("Compose Multiplatform", "JetBrains / Google", "Apache 2.0"),
        AboutLicenseInfo("Kotlin & Coroutines", "JetBrains", "Apache 2.0"),
        AboutLicenseInfo("Ktor Client", "JetBrains", "Apache 2.0"),
        AboutLicenseInfo("SQLDelight", "Cash App / Square", "Apache 2.0"),
        AboutLicenseInfo("MapLibre Native", "MapLibre", "BSD-2-Clause"),
        AboutLicenseInfo("OpenStreetMap & Nominatim", "OSM Contributors", "ODbL"),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BrandShieldLogo(size = 84.dp)
                Text(
                    text = AppBuildConfig.APP_DISPLAY_NAME,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Seguridad familiar sin rastreo continuo",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = if (AppBuildConfig.IS_BETA && !isAdminMode) {
                        Modifier.clickable(
                            interactionSource = versionInteractionSource,
                            indication = null,
                        ) {
                            val now = currentEpochSeconds()
                            versionTapCount = if (now - lastTapEpochSec > 3L) 1 else versionTapCount + 1
                            lastTapEpochSec = now
                            if (versionTapCount >= 7) {
                                versionTapCount = 0
                                showPinDialog = true
                            }
                        }
                    } else {
                        Modifier
                    }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = "VERSIÓN ${AppBuildConfig.VERSION_NAME} (BUILD ${AppBuildConfig.VERSION_CODE})",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (AppBuildConfig.IS_BETA && !isAdminMode && versionTapCount in 4..6) {
                    val remaining = 7 - versionTapCount
                    Text(
                        text = if (remaining == 1) {
                            "1 toque más para acceso admin"
                        } else {
                            "$remaining toques más para acceso admin"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                    )
                }
                if (AppBuildConfig.IS_BETA) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = "Edición Beta por invitación · Sin publicidad",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    if (isAdminMode) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = "Modo administrador activo",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            TextButton(onClick = onDisableAdminMode) {
                                Text("Desactivar")
                            }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AboutSectionHeader(Icons.Default.Person, "Equipo de desarrollo")
                CreditRow("Desarrollado por", AppBuildConfig.DEVELOPER_STUDIO)
                HorizontalDivider()
                CreditRow("Director y Diseño", AppBuildConfig.DESIGNER_NAME)
                HorizontalDivider()
                CreditRow("Arquitectura e IA", "Antigravity")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AboutSectionHeader(Icons.Default.Email, "Soporte y web oficial")
                OutlinedButton(
                    onClick = onOpenTutorial,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ver tutorial guiado")
                }
                OutlinedButton(
                    onClick = {
                        openUrl("mailto:${AppBuildConfig.SUPPORT_EMAIL}?subject=Soporte%20${AppBuildConfig.APP_DISPLAY_NAME.replace(" ", "%20")}")
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Icon(Icons.Default.Email, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Contactar soporte (${AppBuildConfig.SUPPORT_EMAIL})")
                }
                OutlinedButton(
                    onClick = { openUrl(AppBuildConfig.STUDIO_WEB_URL) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Icon(Icons.Default.Public, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Visitar El Loco del Pedal")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AboutSectionHeader(Icons.Default.Lock, "Privacidad y legal")
                Text(
                    "Familia Segura no rastrea tu ubicación 24/7. El GPS se activa únicamente durante un trayecto en curso o al disparar una alerta SOS.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { openUrl("https://ellocodelpedal.duckdns.org/privacy.html") }) {
                    Text("Política de Privacidad")
                }
                TextButton(onClick = { openUrl("https://ellocodelpedal.duckdns.org/terms.html") }) {
                    Text("Términos y Condiciones")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AboutSectionHeader(Icons.Default.Build, "Licencias Open Source")
                libraries.forEachIndexed { index, lib ->
                    if (index > 0) HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lib.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                lib.author,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            lib.license,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        Button(
            onClick = onBack,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Volver")
        }
        Spacer(modifier = Modifier.height(4.dp))
    }

    if (showPinDialog && AppBuildConfig.IS_BETA) {
        AdminPinDialog(
            onVerifyPin = onUnlockAdminMode,
            onDismiss = { showPinDialog = false },
        )
    }
}

@Composable
private fun AboutSectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun CreditRow(role: String, name: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            role,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}
