import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlinxSerialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.googleServices)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.materialIconsExtended)
            implementation(compose.components.resources)

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)

            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)

            implementation(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }

        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.sqldelight.android.driver)
            implementation(libs.play.services.location)
            implementation(libs.maplibre.android)
            implementation(libs.firebase.messaging)
            implementation(libs.unity.ads)
            implementation(libs.play.services.ads.identifier)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native.driver)
        }
    }
}

sqldelight {
    databases {
        create("FamiliaSeguraDb") {
            packageName.set("com.familiasegura.data.local.db")
        }
    }
}

compose.resources {
    packageOfResClass = "com.familiasegura.resources"
}

android {
    namespace = "com.familiasegura.app"
    compileSdk = 34

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.familiasegura.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.0"
    }

    val unityGameId = (project.findProperty("FAMILIA_UNITY_GAME_ID") as? String)
        ?: System.getenv("FAMILIA_UNITY_GAME_ID")
        ?: "800526942"
    val unityBannerPlacement = (project.findProperty("FAMILIA_UNITY_BANNER_PLACEMENT") as? String)
        ?: System.getenv("FAMILIA_UNITY_BANNER_PLACEMENT")
        ?: "BP_Banner_Android"

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("LOCOPEDAL_KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("LOCOPEDAL_STORE_PASS")
                keyAlias = System.getenv("LOCOPEDAL_KEY_ALIAS")
                keyPassword = System.getenv("LOCOPEDAL_KEY_PASS")
            }
        }
    }

    buildTypes {
        val relSigning = signingConfigs.getByName("release")
        getByName("debug") {
            versionNameSuffix = "-beta"
            buildConfigField("boolean", "IS_BETA", "true")
            buildConfigField("String", "UNITY_GAME_ID", "\"\"")
            buildConfigField("String", "UNITY_BANNER_PLACEMENT", "\"\"")
            resValue("string", "app_name", "FAMILIA SEGURA BETA")
            resValue("string", "widget_sos_label", "SOS Familia Segura Beta")
        }
        getByName("release") {
            isMinifyEnabled = false
            if (relSigning.storeFile?.exists() == true) {
                signingConfig = relSigning
            }
            buildConfigField("boolean", "IS_BETA", "false")
            buildConfigField("String", "UNITY_GAME_ID", "\"$unityGameId\"")
            buildConfigField("String", "UNITY_BANNER_PLACEMENT", "\"$unityBannerPlacement\"")
            resValue("string", "app_name", "Familia Segura")
            resValue("string", "widget_sos_label", "SOS Familia Segura")
        }
        create("beta") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            if (relSigning.storeFile?.exists() == true) {
                signingConfig = relSigning
            }
            versionNameSuffix = "-beta"
            buildConfigField("boolean", "IS_BETA", "true")
            buildConfigField("String", "UNITY_GAME_ID", "\"\"")
            buildConfigField("String", "UNITY_BANNER_PLACEMENT", "\"\"")
            resValue("string", "app_name", "FAMILIA SEGURA BETA")
            resValue("string", "widget_sos_label", "SOS Familia Segura Beta")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
