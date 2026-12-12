package com.familiasegura.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.familiasegura.AppBuildConfig

/**
 * Slot reservado para banners publicitarios en versiones Release.
 * Permanece completamente oculto mientras AppBuildConfig.ADS_ENABLED sea false (edición Beta).
 */
@Composable
fun AdBannerSlot(modifier: Modifier = Modifier) {
    if (!AppBuildConfig.ADS_ENABLED) return
}
