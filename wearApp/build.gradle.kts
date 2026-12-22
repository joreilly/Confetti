@file:Suppress("UnstableApiUsage")

import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
    id("kotlinx-serialization")
    id("io.github.takahirom.roborazzi")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.screenshot)
    alias(libs.plugins.composeai.preview)
    id("androidx.baselineprofile")
}

configureCompilerOptions()

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

val versionMajor = 1
val versionMinor = 0

val versionNum: String? by project

fun versionCode(): Int {
    versionNum?.let {
        val code: Int = (versionMajor * 1000000) + (versionMinor * 1000) + it.toInt()
        println("versionCode is set to $code")
        return code
    } ?: return 1
}

fun versionName(): String {
    versionNum?.let {
        val name = "${versionMajor}.${versionMinor}.${versionNum}"
        println("versionName is set to $name")
        return name
    } ?: return "1.0"
}

android {
    compileSdk = WearSdk.compile
    defaultConfig {
        applicationId = "dev.johnoreilly.confetti"
        minSdk = WearSdk.min
        targetSdk = WearSdk.target

        versionCode = 1
        versionName = "1.0"
        versionCode = versionCode()
        versionName = versionName()
    }

    signingConfigs {
        create("confetti") {
            keyAlias = "confetti"
            keyPassword = "confetti"
            storeFile = file("confetti.keystore")
            storePassword = "confetti"
        }
        create("release") {
            storeFile = file("/Users/joreilly/dev/keystore/galwaybus_android.jks")
            keyAlias = keystoreProperties["keyAlias"] as String?
            keyPassword = keystoreProperties["keyPassword"] as String?
            storePassword = keystoreProperties["storePassword"] as String?
            enableV2Signing = true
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
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Robolectric's native-graphics path reflects into
                // `java.nio.DirectByteBuffer.address()`. On JDK 17+ that
                // requires explicit `--add-opens`, otherwise the first
                // call throws InaccessibleObjectException and every
                // subsequent test in the same JVM fails with a cached
                // LinkageError. Affects any batched Roborazzi run on
                // local JDK distributions that don't already open
                // java.nio.
                it.jvmArgs("--add-opens=java.base/java.nio=ALL-UNNAMED")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isShrinkResources = true
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("release")
            setProguardFiles(listOf(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"))
        }
        create("githubRelease") {
            isShrinkResources = true
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("confetti")
            setProguardFiles(listOf(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"))

            matchingFallbacks += listOf("release")
        }
        getByName("debug") {
            isShrinkResources = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("confetti")
        }
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/AL2.0",
                "/META-INF/LGPL2.1",
                "/META-INF/versions/**"
            )
        }
    }

    namespace = "dev.johnoreilly.confetti"

    experimentalProperties["android.experimental.enableScreenshotTest"] = true
}

dependencies {
    baselineProfile(project(":wearBenchmark"))
    implementation(libs.androidx.profileinstaller)
    implementation(platform(libs.firebase.bom))
}

dependencies {
    implementation(enforcedPlatform(libs.compose.bom))
    implementation(platform(libs.coil.bom))
    implementation(platform(libs.koin.bom))
    implementation(platform(libs.kotlinx.coroutines.bom))

    implementation(projects.shared)

    implementation(libs.composeai.preview.annotations)

    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    implementation(libs.compose.ui.tooling)
    implementation(libs.compose.ui.text.google.fonts)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.splash.screen)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.activity.compose)
    implementation(libs.okio)
    implementation(libs.wear.compose.material3)
    implementation(libs.androidx.protolayout.material3)

    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.koin.workmanager)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.koin.android)
    implementation(libs.androidx.lifecycle.livedata.ktx)

    implementation(libs.horologist.tiles)
    implementation(libs.wear.complications.data)

    // Wear Widgets (Glance Wear), which replace the tile.
    implementation(libs.androidx.glance.wear)
    implementation(libs.androidx.glance.wear.core)
    implementation(libs.androidx.wear.remote.interactions)
    implementation(libs.kotlinx.coroutines.guava)

    implementation(libs.androidx.protolayout.proto)
    implementation(libs.androidx.protolayout.expression)
    implementation(libs.androidx.protolayout.expression.pipeline)

    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.play.services.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.googleid)

    implementation(libs.horologist.datalayer)
    implementation(libs.horologist.datalayer.watch)
    implementation(libs.horologist.networkawareness.core)
    implementation(libs.horologist.networkawareness.db)
    implementation(libs.horologist.networkawareness.okhttp)
    api(libs.horologist.images.coil)

    implementation(libs.material3.core)

    implementation(libs.decompose.decompose)
    implementation(libs.decompose.extensions.compose)

    val excludeCrashlyticsConflicts = Action<ExternalModuleDependency> {
        // Crashlytics and PerfMon depend on datastore v1.0 but we're using v1.1
        exclude(group = "androidx.datastore", module = "datastore-preferences")
        // https://github.com/firebase/firebase-android-sdk/issues/5997
        exclude(group = "com.google.firebase", module = "protolite-well-known-types")
    }
    implementation(libs.firebase.crashlytics, excludeCrashlyticsConflicts)
    implementation(libs.firebase.analytics, excludeCrashlyticsConflicts)
    implementation(libs.firebase.performance, excludeCrashlyticsConflicts)
    implementation(libs.firebase.auth, excludeCrashlyticsConflicts)

    implementation(libs.decompose.decompose)
    implementation(libs.decompose.extensions.compose)
    implementation(libs.room.runtime)
    api(libs.coil.base)

    implementation(libs.androidx.protolayout.material)

    implementation(libs.androidx.wear)
    implementation(libs.androidx.wear.phone.interactions)

    coreLibraryDesugaring(libs.desugar)

    debugImplementation(libs.compose.ui.manifest)
    debugImplementation(libs.androidx.complications.rendering)
    implementation(libs.androidx.compose.ui.tooling)
    implementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.glance.wear.tooling.preview)
    debugImplementation(libs.androidx.remote.core)
    debugImplementation(libs.androidx.remote.player.core)
    debugImplementation(libs.androidx.remote.player.view)

    testImplementation(libs.androidx.remote.core)
    testImplementation(libs.androidx.glance.wear.tooling.preview)
    testImplementation(libs.compose.ui.tooling.preview)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.koin.test)
    testImplementation(libs.koin.test.junit4)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.complications.rendering)
    testImplementation(libs.horologist.roboscreenshots)
    testImplementation(libs.horologist.images.coil)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.rule)
    implementation(libs.coil.test)
    implementation(kotlin("test"))

    screenshotTestImplementation(libs.androidx.compose.ui.tooling)

    // Livery (server-driven conference designs and widgets), in every variant. Whether it draws is
    // Remote Config's call at launch (livery_enabled, off by default): otherwise the app draws its
    // own composables and widgets and never builds Livery. See livery/android/README.md.
    implementation(projects.livery.android)
    // The contracts' data classes and actions, which the Wear slots fill.
    implementation(projects.livery.contracts)
    // Livery's catalog client (liveryHttpClient: Ktor over the app's OkHttpClient).
    implementation(platform(libs.ktor.bom))
    implementation(libs.ktor.client.okhttp)
    // The Livery Wear widgets: Glance Wear, drawn from the series' Livery templates.
    implementation(platform(libs.livery.bom))
    implementation(libs.livery.wear.widgets)
    implementation(platform(libs.rc.players.bom))
    implementation(libs.rc.player.compose) { exclude(group = "io.ktor", module = "ktor-client-cio") }
    implementation(libs.livery.compose) { exclude(group = "io.ktor", module = "ktor-client-cio") }
    implementation(libs.rc.player.edit)
}

tasks.register<PlayStoreScreenshotTask>("generateImages") {
    selectedImages.from("snapshot/ConferenceScreenTest/conferencesScreen[GenericLargeRound].png")
    selectedImages.from("snapshot/SessionsScreenTest/sessionsScreen[GenericLargeRound].png")
    selectedImages.from("snapshot/SessionsDetailsTest/sessionDetailsScreen[GenericLargeRound].png")
    selectedImages.from("snapshot/SpeakerDetailsTest/speakerDetailsScreen[GenericLargeRound].png")
    selectedImages.from("snapshot/ConferenceHomeScreenTest/conferenceHomeScreen[GenericLargeRound].png")
    output.set(file("../fastlane/metadata/android/en-US/images/wearScreenshots"))
}

tasks.register<ReadmeScreenshotTask>("readmeScreenshot") {
    selectedImages.from("snapshot/ConferenceScreenTest/conferencesScreen[GenericLargeRound].png")
    selectedImages.from("snapshot/SessionsScreenTest/sessionsScreen[GenericLargeRound].png")
    selectedImages.from("snapshot/SessionsDetailsTest/sessionDetailsScreen[GenericLargeRound].png")
    selectedImages.from("snapshot/SpeakerDetailsTest/speakerDetailsScreen[GenericLargeRound].png")
    output.set(file("images/wearScreenshots.png"))
}

baselineProfile {
    // Profiles are generated on an emulator (.github/workflows/baseline-profiles.yml) and checked in
    // under src/main/generated/baselineProfiles so every build type uses them without needing a device.
    automaticGenerationDuringBuild = false
    saveInSrc = true
    mergeIntoMain = true
    dexLayoutOptimization = true
}

// The plugin's profiling builds copy release's signing config, whose keystore isn't checked in.
// They're only installed on the generator's emulator, so sign them with the committed key.
androidComponents {
    onVariants(selector().withBuildType("nonMinifiedRelease")) {
        it.signingConfig.setConfig(android.signingConfigs.getByName("confetti"))
    }
    onVariants(selector().withBuildType("benchmarkRelease")) {
        it.signingConfig.setConfig(android.signingConfigs.getByName("confetti"))
    }
}
