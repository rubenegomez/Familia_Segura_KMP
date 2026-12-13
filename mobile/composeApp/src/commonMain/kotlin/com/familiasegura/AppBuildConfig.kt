package com.familiasegura

expect fun platformIsBetaBuild(): Boolean
expect fun platformVersionName(): String
expect fun platformVersionCode(): Int

object AppBuildConfig {
    val IS_BETA: Boolean
        get() = platformIsBetaBuild()
    val ADS_ENABLED: Boolean
        get() = !IS_BETA
    val ALLOW_SERVER_CONFIG: Boolean
        get() = IS_BETA
    val APP_DISPLAY_NAME: String
        get() = if (IS_BETA) "FAMILIA SEGURA BETA" else "Familia Segura"
    val VERSION_NAME: String
        get() = platformVersionName()
    val VERSION_CODE: Int
        get() = platformVersionCode()
    const val DEVELOPER_STUDIO = "El Loco del Pedal"
    const val DESIGNER_NAME = "Ruben Ernesto Gomez"
    const val SUPPORT_EMAIL = "rubeng69@hotmail.com"
    const val STUDIO_WEB_URL = "https://ellocodelpedal.duckdns.org/index.html"
}
