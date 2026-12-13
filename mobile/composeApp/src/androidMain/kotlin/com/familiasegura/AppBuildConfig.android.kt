package com.familiasegura

import com.familiasegura.app.BuildConfig

actual fun platformIsBetaBuild(): Boolean = BuildConfig.IS_BETA

actual fun platformVersionName(): String = BuildConfig.VERSION_NAME

actual fun platformVersionCode(): Int = BuildConfig.VERSION_CODE
