@file:Suppress("UnstableApiUsage")

import java.util.*

plugins {
    id("com.android.library")
    alias(libs.plugins.koin.compiler)
}

configureCompilerOptions()

android {
    compileSdk = AndroidSdk.compile
    defaultConfig {
        minSdk = AndroidSdk.min
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        buildConfig = true
    }

    namespace = "dev.johnoreilly.confetti.car"
}

dependencies {
    implementation(platform(libs.coil.bom))

    implementation(projects.shared)

    implementation(libs.coil.compose)

    implementation(libs.car.app.auto)


    coreLibraryDesugaring(libs.desugar)
}
