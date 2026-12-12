package com.familiasegura

object AppBuildConfig {
    const val IS_BETA = true
    const val ADS_ENABLED = !IS_BETA
    const val ALLOW_SERVER_CONFIG = IS_BETA
    val APP_DISPLAY_NAME = if (IS_BETA) "FAMILIA SEGURA BETA" else "Familia Segura"
    const val VERSION_NAME = "0.1.0-beta"
    const val VERSION_CODE = 1
    const val DEVELOPER_STUDIO = "El Loco del Pedal"
    const val DESIGNER_NAME = "Ruben Ernesto Gomez"
    const val SUPPORT_EMAIL = "rubeng69@hotmail.com"
    const val STUDIO_WEB_URL = "https://ellocodelpedal.duckdns.org/index.html"
}
