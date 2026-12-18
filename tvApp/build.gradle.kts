plugins {
    id("com.android.application")
    alias(libs.plugins.compose.compiler)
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
    }

    packaging {
        resources {
            excludes += listOf("/META-INF/AL2.0", "/META-INF/LGPL2.1", "/META-INF/versions/**")
        }
    }
}

dependencies {
    implementation(projects.shared)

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

    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
}
