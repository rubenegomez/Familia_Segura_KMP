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
            implementation(libs.unity.mediation)
            implementation(libs.unity.adapter)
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
        versionCode = 4
        versionName = "1.0.2"
    }

    val unityAppKey = (project.findProperty("FAMILIA_UNITY_APP_KEY") as? String)
        ?: System.getenv("FAMILIA_UNITY_APP_KEY")
        ?: "2a9197cd5"
    val unityBannerUnitId = (project.findProperty("FAMILIA_UNITY_BANNER_UNIT_ID") as? String)
        ?: System.getenv("FAMILIA_UNITY_BANNER_UNIT_ID")
        ?: "6i1lbvho0voo7j3a"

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
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta"
            buildConfigField("boolean", "IS_BETA", "true")
            buildConfigField("String", "UNITY_APP_KEY", "\"\"")
            buildConfigField("String", "UNITY_BANNER_UNIT_ID", "\"\"")
            resValue("string", "app_name", "FAMILIA SEGURA BETA")
            resValue("string", "widget_sos_label", "SOS Familia Segura Beta")
        }
        getByName("release") {
            isMinifyEnabled = false
            if (relSigning.storeFile?.exists() == true) {
                signingConfig = relSigning
            }
            buildConfigField("boolean", "IS_BETA", "false")
            buildConfigField("String", "UNITY_APP_KEY", "\"$unityAppKey\"")
            buildConfigField("String", "UNITY_BANNER_UNIT_ID", "\"$unityBannerUnitId\"")
            resValue("string", "app_name", "Familia Segura")
            resValue("string", "widget_sos_label", "SOS Familia Segura")
        }
        create("beta") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            if (relSigning.storeFile?.exists() == true) {
                signingConfig = relSigning
            }
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta"
            buildConfigField("boolean", "IS_BETA", "true")
            buildConfigField("String", "UNITY_APP_KEY", "\"\"")
            buildConfigField("String", "UNITY_BANNER_UNIT_ID", "\"\"")
            resValue("string", "app_name", "FAMILIA SEGURA BETA")
            resValue("string", "widget_sos_label", "SOS Familia Segura Beta")
        }
    }

    sourceSets {
        getByName("debug") {
            res.srcDir("src/androidBeta/res")
        }
        getByName("beta") {
            res.srcDir("src/androidBeta/res")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
