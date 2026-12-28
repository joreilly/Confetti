@file:Suppress("UnstableApiUsage")

import java.io.FileInputStream
import java.util.*

plugins {
    id("com.android.application")
    id("com.google.devtools.ksp")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
    id("io.github.takahirom.roborazzi")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.koin.compiler)
    alias(libs.plugins.screenshot)
    // Design-catalog sticker sheet: discovers the @Preview functions in ComponentCatalog.kt /
    // AndroidScreenPreviews.kt and renders them for the published mobile catalog (see
    // catalog.mobile.spec.json + the design-artifacts workflow). Mirrors :wearApp.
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
    compileSdk = AndroidSdk.compile
    defaultConfig {
        applicationId = "dev.johnoreilly.confetti"
        minSdk = AndroidSdk.min
        targetSdk = AndroidSdk.target

        versionCode = versionCode()
        versionName = versionName()
    }

    androidResources {
        localeFilters += listOf("en", "fr")
    }

    signingConfigs {
        create("confetti") {
            keyAlias = "confetti"
            keyPassword = "confetti"
            storeFile = file("confetti.keystore")
            storePassword = "confetti"
        }
        create("release") {
            (keystoreProperties["keyPath"] as String?)?.let {
                storeFile = file(it)
            }
            keyAlias = keystoreProperties["keyAlias"] as String?
            keyPassword = keystoreProperties["keyPassword"] as String?
            storePassword = keystoreProperties["storePassword"] as String?
            enableV2Signing = true
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // One JVM per test class: SessionNotificationTest (SDK 30) and the native-graphics
            // screenshot tests (SDK 35) both make Robolectric load its native runtime, and in a shared
            // JVM the second load fails with FileSystemAlreadyExistsException (maybeCopyFonts) — the
            // "flaky" SpeakerDetailsScTest, which failed whenever Gradle ran it after the other.
            all { it.forkEvery = 1 }
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        getByName("release") {
            isShrinkResources = true
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("release")
            setProguardFiles(
                listOf(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
                )
            )
        }
        create("githubRelease") {
            isShrinkResources = true
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("confetti")
            setProguardFiles(
                listOf(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
                )
            )

            matchingFallbacks += listOf("release")
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("confetti")
        }
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/AL2.0",
                "/META-INF/LGPL2.1",
                "/META-INF/versions/**",
                // Several of ADK's dependencies ship these.
                "/META-INF/INDEX.LIST",
                "/META-INF/DEPENDENCIES",
            )
        }
    }

    namespace = "dev.johnoreilly.confetti"

    experimentalProperties["android.experimental.enableScreenshotTest"] = true
}

ksp {
    arg("appfunctions:aggregateAppFunctions", "true")
}


kotlin {
    compilerOptions {
        optIn.add("androidx.compose.material.ExperimentalMaterialApi")
    }
}

// No Firebase measurement in unit tests: under Robolectric its background service fails
// bytecode verification and can crash the test JVM.
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    exclude(group = "com.google.android.gms", module = "play-services-measurement")
    exclude(group = "com.google.android.gms", module = "play-services-measurement-impl")
    exclude(group = "com.google.android.gms", module = "play-services-measurement-sdk")
}

dependencies {
    baselineProfile(project(":androidBenchmark"))
    implementation(libs.androidx.profileinstaller)
    implementation(enforcedPlatform(libs.compose.bom))
    implementation(platform(libs.coil.bom))
    implementation(platform(libs.coil3.bom))
    implementation(platform(libs.koin.bom))

    implementation(projects.common.car)
    implementation(projects.shared)
    // Livery (server-driven conference designs). Whether it draws is Remote Config's call at
    // launch (livery_enabled, off by default): otherwise the app draws its own composables and
    // never builds Livery. See livery/android/README.md.
    implementation(projects.livery.android)
    implementation(projects.livery.contracts)
    implementation(platform(libs.livery.bom))
    implementation(libs.livery.launcher.widgets)
    debugImplementation(platform(libs.rc.players.bom))
    debugImplementation(libs.rc.widget.launcher.core)
    implementation(libs.livery.client)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling)
    implementation(libs.compose.material)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.coil.compose)
    // coil3 (used by the shared CMP components) — needed for the design-catalog preview image handler.
    implementation(libs.coil3.compose)
    // @ThemeCatalog, for the alternative-theme providers in ConfettiThemeCatalogs.kt — BINARY
    // retention, scanned off the compiled classes by the preview plugin. Mirrors :wearApp.
    implementation(libs.composeai.preview.annotations)

    implementation(libs.decompose.decompose)
    implementation(libs.decompose.extensions.compose)

    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.material3.core)
    implementation(libs.splash.screen)

    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.appfunctions)
    implementation(libs.mlkit.genai.agent)
    // kxml2 carries its own org.xmlpull classes, which Android has too, and R8 refuses the second
    // copy. ADK only uses it to describe tools as XML in a prompt, which nothing here does.
    val excludeXmlParser = Action<ExternalModuleDependency> {
        exclude(group = "net.sf.kxml", module = "kxml2")
    }
    implementation(libs.adk.core, excludeXmlParser)
    implementation(libs.adk.firebase, excludeXmlParser)
    ksp(libs.androidx.appfunctions.compiler)

    implementation(libs.horologist.datalayer)
    implementation(libs.horologist.datalayer.phone)

    val excludeCrashlyticsConflicts = Action<ExternalModuleDependency> {
        // Crashlytics and PerfMon depend on datastore v1.0 but we're using v1.1
        exclude(group = "androidx.datastore", module = "datastore-preferences")
        // https://github.com/firebase/firebase-android-sdk/issues/5997
        exclude(group = "com.google.firebase", module = "protolite-well-known-types")
    }
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.appcheck.playintegrity)
    // Only in debug builds: its tokens let any build through. compileOnly for the code that picks it
    // when BuildConfig.DEBUG.
    compileOnly(libs.firebase.appcheck.debug)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation(libs.firebase.crashlytics, excludeCrashlyticsConflicts)
    implementation(libs.firebase.analytics, excludeCrashlyticsConflicts)
    implementation(libs.firebase.performance, excludeCrashlyticsConflicts)
    implementation(libs.play.services.auth)
    coreLibraryDesugaring(libs.desugar)

    implementation(libs.googleid)
    implementation(libs.androidx.credentials.play.services.auth)

    testImplementation(libs.junit)
    // NextSessionProviderTest calls confettiLiveryStyling, whose signature includes CardFailurePolicy.
    testCompileOnly(libs.livery.compose)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.koin.test)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.rule)
    testImplementation(libs.coil.test)
    // SpeakerPhotoLoadingTest: Coil's ktor3 fetcher uses HttpClient(), whose engine must be OkHttp
    // in every variant (:livery pulls rc-player-compose, which must not add CIO).
    testImplementation(platform(libs.ktor.bom))
    testImplementation(libs.ktor.client.okhttp)
    debugImplementation(libs.compose.ui.manifest)

    screenshotTestImplementation(libs.androidx.compose.ui.tooling)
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
