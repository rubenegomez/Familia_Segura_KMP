package com.familiasegura.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.familiasegura.AppBuildConfig
import com.familiasegura.ads.UnifiedAdBanner

/**
 * Slot reservado para banners publicitarios no intrusivos en versiones Release.
 * Permanece completamente oculto mientras AppBuildConfig.ADS_ENABLED sea false (edición Beta)
 * o cuando exista una emergencia/pantalla crítica activa (SOS o Notificaciones).
 */
@Composable
fun AdBannerSlot(
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
) {
    if (!AppBuildConfig.ADS_ENABLED || hidden) return
    UnifiedAdBanner(modifier = modifier)
}
