plugins {
    id("com.android.application")
    // Firebase Remote Config's livery_enabled switches Livery on, as on the phone and watch.
    id("com.google.gms.google-services")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.koin.compiler)
    alias(libs.plugins.testballoon)
}

configureCompilerOptions()

android {
    namespace = "dev.johnoreilly.confetti.tv"
    compileSdk = AndroidSdk.compile

    defaultConfig {
        // Same listing as the phone and Wear apps: Play serves this APK to Android TV devices.
        applicationId = "dev.johnoreilly.confetti"
        minSdk = AndroidSdk.min
        targetSdk = AndroidSdk.target
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        create("confetti") {
            keyAlias = "confetti"
            keyPassword = "confetti"
            storeFile = rootProject.file("wearApp/confetti.keystore")
            storePassword = "confetti"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("confetti")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("confetti")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // LaunchTest opens the real app in Robolectric.
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources {
            excludes += listOf("/META-INF/AL2.0", "/META-INF/LGPL2.1", "/META-INF/versions/**")
        }
    }
}

dependencies {
    implementation(projects.shared)
    // Livery (server-driven conference designs) for the display's session cards. Whether it draws
    // is Remote Config's call at launch (livery_enabled, off by default): otherwise the TV draws
    // its own cards and never builds Livery. See livery/android/README.md.
    implementation(projects.livery.android)
    implementation(projects.livery.contracts)
    // Livery's catalog client (liveryHttpClient: Ktor over the app's OkHttpClient).
    implementation(platform(libs.ktor.bom))
    implementation(libs.ktor.client.okhttp)

    implementation(enforcedPlatform(libs.compose.bom))
    implementation(platform(libs.koin.bom))
    implementation(platform(libs.coil3.bom))

    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.compose.ui)
    implementation(libs.androidx.tv.material)
    implementation(libs.coil3.compose)
    implementation(libs.koin.android)
    implementation(libs.kotlinx.datetime)

    coreLibraryDesugaring(libs.desugar)

    debugImplementation(libs.compose.ui.tooling)

    // Runs the suites: an Android unit test task looks for JUnit 4 classes, and TestBalloon makes one.
    testImplementation(libs.junit)
    testImplementation(projects.testing.server)
    testImplementation(libs.testballoon.core)
    testImplementation(libs.testballoon.robolectric)
    testImplementation(kotlin("test"))
    testImplementation(libs.robolectric)
}
