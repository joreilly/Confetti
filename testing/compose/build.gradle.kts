// TestBalloon with Compose, for the Android tests (see ComposeTest.kt).
plugins {
    id("com.android.library")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.testballoon)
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

    buildFeatures {
        compose = true
    }

    namespace = "dev.johnoreilly.confetti.testing.compose"
}

dependencies {
    api(enforcedPlatform(libs.compose.bom))
    api(libs.compose.ui.test)
    api(libs.testballoon.core)

    debugImplementation(libs.compose.ui.manifest)

    testImplementation(libs.material3.core)
    // Runs the suites: an Android unit test task looks for JUnit 4 classes, and TestBalloon makes one.
    testImplementation(libs.junit)
    testImplementation(libs.testballoon.robolectric)
    testImplementation(libs.robolectric)
    testImplementation(kotlin("test"))
}
