package com.familiasegura.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.familiasegura.platform.requestRuntimePermissions
import com.familiasegura.ui.theme.LocalAccessibleMode

private data class TutorialStep(
    val title: String,
    val description: String,
    val tip: String,
    val icon: ImageVector,
    val isWarning: Boolean = false,
    val showPermissionAction: Boolean = false,
)

@Composable
fun TutorialDialog(
    onDismiss: () -> Unit,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 56.dp else 44.dp
    var stepIndex by remember { mutableIntStateOf(0) }

    val steps = remember {
        listOf(
            TutorialStep(
                title = "1. Ubicación \"Permitir siempre\"",
                description = "Familia Segura no te rastrea 24/7, pero necesita permiso de ubicación \"Permitir siempre\" para detectar tu llegada automática o enviar tu posición ante un SOS con la pantalla apagada.",
                tip = "En Ajustes del celular → Aplicaciones → Familia Segura → Permisos → Ubicación, elegí \"Permitir siempre\".",
                icon = Icons.Default.LocationOn,
                showPermissionAction = true,
            ),
            TutorialStep(
                title = "2. Lugares frecuentes",
                description = "En la pestaña Lugares podés guardar Casa, Trabajo o Escuela tocando el mapa y ajustando el radio de llegada (por defecto 150 m).",
                tip = "Al entrar en ese radio durante un viaje, se envía automáticamente el aviso \"Llegué bien\" a tu círculo.",
                icon = Icons.Default.Place,
            ),
            TutorialStep(
                title = "3. Viaje con tiempo estimado (ETA)",
                description = "En la pestaña Viaje elegí tu destino, el tiempo estimado y a quién avisar. Si llegás antes, podés tocar \"Llegué bien\" manualmente.",
                tip = "Si el tiempo estimado vence sin registrar llegada, el servidor avisa automáticamente a tus destinatarios.",
                icon = Icons.Default.DirectionsCar,
            ),
            TutorialStep(
                title = "4. Botón y Widget SOS",
                description = "El botón rojo SOS inicia una cuenta regresiva silenciosa de 5 segundos y envía tu ubicación de emergencia al círculo.",
                tip = "También podés agregar el Widget SOS en la pantalla de inicio del celular y cargar contactos de emergencia en Ajustes.",
                icon = Icons.Default.Warning,
                isWarning = true,
            ),
        )
    }

    val current = steps[stepIndex]
    val isLast = stepIndex == steps.lastIndex

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Guía rápida (${stepIndex + 1}/${steps.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (!isLast) {
                        TextButton(onClick = onDismiss) {
                            Text("Saltar")
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        color = if (current.isWarning) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = CircleShape,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = current.icon,
                                contentDescription = null,
                                tint = if (current.isWarning) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = current.description,
                    style = MaterialTheme.typography.bodyLarge,
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = current.tip,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                if (current.showPermissionAction) {
                    OutlinedButton(
                        onClick = { requestRuntimePermissions() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Revisar permisos ahora")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    steps.indices.forEach { idx ->
                        val active = idx == stepIndex
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (active) 10.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else Color.Gray.copy(alpha = 0.35f),
                                ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (stepIndex > 0) {
                        OutlinedButton(
                            onClick = { stepIndex-- },
                            modifier = Modifier.weight(1f).heightIn(min = btnHeight),
                        ) {
                            Text("Anterior")
                        }
                    }
                    Button(
                        onClick = {
                            if (isLast) onDismiss() else stepIndex++
                        },
                        modifier = Modifier.weight(1f).heightIn(min = btnHeight),
                    ) {
                        Text(if (isLast) "¡Entendido!" else "Siguiente")
                    }
                }
            }
        }
    }
}
