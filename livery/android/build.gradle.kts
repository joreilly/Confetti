// Confetti's server-driven UI (Livery: Remote Compose templates per conference). The phone and
// Wear apps depend on it in every variant and draw it unless Remote Config's livery_enabled
// turns it off. See livery/README.md.
plugins {
    id("com.android.library")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.metro)
    // Livery's catalog builder, for its BuildLiveryCatalog task type only: the plugin itself bundles
    // one catalog, and Confetti bundles one per series (below).
    alias(libs.plugins.livery.catalog) apply false
    alias(libs.plugins.testballoon)
}

configureCompilerOptions()

android {
    compileSdk = AndroidSdk.compile
    defaultConfig {
        minSdk = AndroidSdk.min
        // -Pconfetti.livery.arm=native|livery pins the sdui arm (QA, screenshots).
        buildConfigField("String", "FORCED_ARM", "\"${findProperty("confetti.livery.arm") ?: ""}\"")
        // Where a pull request's catalogs are (the Livery templates workflow's review job publishes
        // them, unsigned, for same-repo pull requests): what the developer setting and the
        // https://confetti-app.dev/livery/pr/<n> link preview for an hour. {pr} and {series} are
        // filled in; -Pconfetti.livery.prTemplates= (empty) turns previews off.
        val prTemplates = findProperty("confetti.livery.prTemplates") as String?
            ?: "https://raw.githubusercontent.com/joreilly/Confetti/refs/heads/livery-review/pr-{pr}-{series}/channel/"
        buildConfigField("String", "PULL_REQUEST_TEMPLATES_URL", "\"$prTemplates\"")
    }

    buildTypes {
        // Each series is served from <url>/<series>/manifest.json: the livery-templates branch the
        // Livery templates workflow publishes. Until it has published (404), the app draws the
        // bundled catalogs. -Pconfetti.livery.templates=<url> points at another (a fork's
        // raw.githubusercontent.com/<owner>/Confetti/livery-templates/catalogs, a PR's channel).
        //
        // Release (and the app's build types that fall back to it) accepts only manifests signed
        // by the key in signing/<key id>.pub, which the Livery templates workflow signs with (the
        // LIVERY_SIGNING_KEY secret): without that file it doesn't fetch, and draws the catalogs
        // bundled into the APK. Debug also accepts unsigned channels (a PR's, a fork's).
        val templates = findProperty("confetti.livery.templates") as String?
        val defaultTemplates = "https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/catalogs"
        val keyId = "confetti"
        val publicKey = file("signing/$keyId.pub").takeIf { it.isFile }?.readText()?.trim().orEmpty()
        getByName("debug") {
            buildConfigField("String", "TEMPLATES_URL", "\"${templates ?: defaultTemplates}\"")
            buildConfigField("boolean", "TEMPLATES_SIGNED", "false")
        }
        getByName("release") {
            val url = templates ?: defaultTemplates.takeIf { publicKey.isNotEmpty() }.orEmpty()
            buildConfigField("String", "TEMPLATES_URL", "\"$url\"")
            buildConfigField("boolean", "TEMPLATES_SIGNED", "true")
        }
        all {
            buildConfigField("String", "TEMPLATES_KEY_ID", "\"$keyId\"")
            buildConfigField("String", "TEMPLATES_PUBLIC_KEY", "\"$publicKey\"")
        }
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
        compose = true
        buildConfig = true
    }

    namespace = "dev.johnoreilly.confetti.livery"
}

dependencies {
    implementation(enforcedPlatform(libs.compose.bom))
    implementation(projects.shared)
    implementation(projects.livery.contracts)
    // Livery and the Remote Compose players come from their BOMs, the same ones :livery:catalog
    // captures the templates with, so the app plays a document with the player it was made for.
    implementation(platform(libs.livery.bom))
    implementation(platform(libs.rc.players.bom))
    implementation(libs.livery.client)
    // Turns a server's card into a contract's data, as the catalog says (optional places).
    implementation(libs.livery.projection)
    implementation(libs.livery.compose) {
        // rc-player-compose declares Ktor's CIO engine but never uses it; beside OkHttp it would
        // make HttpClient()'s default engine arbitrary for the app's own clients too.
        exclude(group = "io.ktor", module = "ktor-client-cio")
    }
    // The UI the cloud assistant writes (assistant/, A2UI): AndroidX draws A2UI and its basic
    // catalog, and Livery's contracts are components beside it.
    implementation(libs.livery.a2ui)
    implementation(libs.a2ui.compose.ui)
    implementation(libs.a2ui.material3)
    implementation(platform(libs.coil3.bom))
    implementation(libs.coil3.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.material3.core)
    // The window size class the shared screens take.
    implementation(libs.compose.material3.adaptive)
    implementation(libs.livery.compose.material3)
    implementation(libs.kotlinx.datetime)
    // Drops Livery's crash markers written ahead of a card when the app leaves the foreground (ConfettiLivery.kt).
    implementation(libs.androidx.lifecycle.process)
    // Livery's catalog and image fetches on the app's own OkHttpClient (ConfettiLivery.kt).
    implementation(libs.okhttp)
    implementation(platform(libs.ktor.bom))
    implementation(libs.ktor.client.okhttp)
    // The sdui experiment's arm per conference (Firebase A/B Testing over Remote Config).
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.config)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.manifest)

    // Runs the suites: an Android unit test task looks for JUnit 4 classes, and TestBalloon makes one.
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.testballoon.core)
    testImplementation(libs.testballoon.robolectric)
    testImplementation(kotlin("test"))
    testImplementation(projects.testing.compose)
    testImplementation(libs.test.core)
    // SessionShareCardTest: what the share sheet is given.
    testImplementation(libs.livery.share)

    coreLibraryDesugaring(libs.desugar)
}

// Each series catalog (confetti, the base, and any conference's), generated from the Kotlin designs
// at build time by :livery:catalog:assembleLiveryCatalogs (the phone designs and their Wear
// variants) and built and checked like
// `livery build --inspect` into this module's assets at livery/<series>/, where
// AndroidBundled.fromAssets(context, "livery/<series>") reads it back. The bundled copy has serial 0,
// so a catalog the app downloads (the livery-templates branch) always replaces it.
val liveryCatalogs = rootProject.layout.projectDirectory.dir("livery/catalog/catalogs").asFile
    .listFiles { f -> f.isDirectory }.orEmpty().map { it.name }.sorted()
val generatedLiveryCatalogs = rootProject.layout.projectDirectory.dir("livery/catalog/build/livery/catalogs")
val liveryCatalogTasks = liveryCatalogs.map { series ->
    tasks.register<ee.schimke.livery.gradle.BuildLiveryCatalog>("buildLiveryCatalog${series.replaceFirstChar { it.uppercase() }}") {
        group = "build"
        description = "Builds the $series Livery catalog into generated assets"
        dependsOn(":livery:catalog:assembleLiveryCatalogs")
        source.set(generatedLiveryCatalogs.dir(series))
        assetsPath.set("livery/$series")
        inspect.set(true)
        defaultAnimations.set(false)
        outputDir.set(layout.buildDirectory.dir("generated/livery/$series"))
    }
}

androidComponents {
    onVariants { variant ->
        liveryCatalogTasks.forEach { variant.sources.assets?.addGeneratedSourceDirectory(it, ee.schimke.livery.gradle.BuildLiveryCatalog::outputDir) }
    }
}
