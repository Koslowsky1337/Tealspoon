import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Der Signaturschlüssel kommt nur aus der Umgebung (GitHub Secrets), nie aus dem Repo.
val keystoreFile = System.getenv("TEALSPOON_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "app.tealspoon"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.tealspoon"
        minSdk = 26
        targetSdk = 36
        versionCode = build
        versionName = "0.3.$build"
    }

    signingConfigs {
        if (keystoreFile != null) {
            create("release") {
                storeFile = keystoreFile
                storePassword = System.getenv("TEALSPOON_KEYSTORE_PASSWORD")
                keyAlias = "tealspoon"
                keyPassword = System.getenv("TEALSPOON_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            resValue("string", "app_name", "Tealspoon")
            signingConfig = signingConfigs.findByName("release")
            // x86_64 nur für die Update-Probe auf dem Emulator.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") + if (System.getenv("TEALSPOON_PROBE") != null) listOf("x86_64") else emptyList() }
        }
        debug {
            applicationIdSuffix = ".test"
            resValue("string", "app_name", "Tealspoon Test")
            // Mit dem eigenen Schlüssel ist auch die Test-App dauerhaft aktualisierbar.
            signingConfigs.findByName("release")?.let { signingConfig = it }
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        abortOnError = false
    }

    testOptions {
        unitTests.all { it.testLogging { events("failed"); showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.navigation)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.work)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.barcode)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
