import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Own fork's private key. A release without this file remains unsigned, never debug-signed.
val releaseKeystoreProperties = rootProject.file(".private/release-keystore.properties")
val releaseKeystore = Properties().apply {
    if (releaseKeystoreProperties.exists()) {
        releaseKeystoreProperties.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.silvershadow.ezscreenshot"
    compileSdk = 36
    // Opt in to same-signer instrumentation of the actual release APK without a debug app install.
    testBuildType = providers.gradleProperty("instrumentedBuildType").getOrElse("debug")

    defaultConfig {
        applicationId = "com.silvershadow.ezscreenshot"
        minSdk = 31
        targetSdk = 36
        versionCode = 12
        versionName = "0.2.4"
        testInstrumentationRunner = "com.silvershadow.ezscreenshot.PrivateStorageInstrumentation"
        // Conscrypt also ships 32-bit x86, which no phone uses.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    signingConfigs {
        getByName("debug") {
            System.getenv("DEBUG_KEYSTORE_PATH")?.let { path ->
                storeFile = file(path)
                storePassword = System.getenv("DEBUG_KEYSTORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("DEBUG_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("DEBUG_KEY_PASSWORD") ?: "android"
            }
        }
        create("release") {
            if (releaseKeystoreProperties.exists()) {
                storeFile = rootProject.file(releaseKeystore.getProperty("storeFile"))
                storePassword = releaseKeystore.getProperty("storePassword")
                keyAlias = releaseKeystore.getProperty("keyAlias")
                keyPassword = releaseKeystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (releaseKeystoreProperties.exists()) {
                signingConfigs.getByName("release")
            } else {
                null
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    // Compressed native libraries keep the download small.
    packaging { jniLibs { useLegacyPackaging = true } }

    buildFeatures {
        compose = true
        aidl = true
    }

    applicationVariants.all {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
                "EZScreenShot-${versionName}-${buildType.name}.apk"
        }
    }
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.paging:paging-runtime-ktx:3.3.2")
    implementation("androidx.paging:paging-compose:3.3.2")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.10.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")


    // Pairing with Wireless debugging: SPAKE2 for the pairing code, Conscrypt for TLS 1.3 key export.
    implementation("com.github.MuntashirAkon.spake2-java:spake2-android:2.2.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
}
