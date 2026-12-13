package com.familiasegura.ads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.familiasegura.AppBuildConfig

actual fun initAdsPlatform() = Unit

@Composable
actual fun UnifiedAdBanner(modifier: Modifier) {
    if (!AppBuildConfig.ADS_ENABLED) return
    HouseAdBanner(modifier = modifier)
}
