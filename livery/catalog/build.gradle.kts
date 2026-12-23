import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Confetti's Livery catalog: conference-styled Remote Compose templates (droidcon, KotlinConf, ...)
// authored as @RemoteComposable functions with rc-players' Compose Multiplatform fork of
// remote-creation-compose, captured to .rc on the JVM (no Android runtime, no emulator).
//
// The source is always Kotlin. A .rc is build output, or lives on the livery-templates branch the
// workflow publishes; it is never committed. catalogs/<series>/ holds only the hand-edited data
// (themes/, placements/, experiments/, fonts/).
//
//   ./gradlew :livery:catalog:test                     captures every template and checks it plays
//   ./gradlew :livery:catalog:captureLiveryCatalog     each series' catalog into build/livery/captured/<series>/
//   ./gradlew :livery:catalog:renderLiveryCatalog      the previews into build/livery/renders/
//   ./gradlew :livery:catalog:buildLiveryChannels      `livery build --inspect` of each series into
//                                                     build/livery-channels/<series>/, what the
//                                                     livery-templates branch serves
//   ./gradlew :livery:catalog:drawLinkImages           each current session's link preview picture
plugins {
    kotlin("jvm")
    id("org.jetbrains.compose")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.livery.catalog)
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(platform(libs.rc.players.bom))
    // Authoring: the CMP fork of androidx remote-creation-compose (JVM + Android + iOS).
    implementation(libs.rc.remote.creation.compose)
    // Wear widget templates: the watch's container as named values, and each target's capture profile.
    implementation(libs.rc.widget.creation)
    // Playing back (previews, tests): the Compose player and Livery's contract binding.
    implementation(libs.rc.player.compose)
    implementation(projects.livery.contracts)
    implementation(platform(libs.livery.bom))
    implementation(libs.livery.compose)
    implementation(libs.livery.render)
    implementation(libs.livery.compose.material3)
    implementation(compose.desktop.currentOs)
    // Material 3 dynamic schemes, for the renders of a user's dynamic colours.
    implementation(compose.material3)
    implementation(libs.materialkolor)
    implementation(platform(libs.kotlinx.serialization.bom))
    implementation(libs.kotlinx.serialization)

    testImplementation(kotlin("test"))
    testImplementation(platform(libs.livery.bom))
    testImplementation(libs.livery.client)
}

// One catalog per conference series: catalogs/confetti (the base), and one per conference. Only the
// hand-edited data is here. Livery's plugin captures the designs (captureLiveryCatalog: GenerateCatalog's
// main, cached on this module's code and the hand-edited data) into build/livery/captured/<series>.
val catalogsDir = layout.projectDirectory.dir("catalogs")

livery {
    source.set(catalogsDir)
    capture { mainClass.set("dev.johnoreilly.confetti.livery.GenerateCatalogKt") }
}
val capturedCatalogsDir = livery.capture.outputDir

// Each series' whole catalog: this module's capture and :livery:wear-designs' Wear variants of the
// same designs (captured with Wear's Remote Material 3), in build/livery/catalogs/<series>. What
// the channels, the app's bundled copies and the pull request review build from.
val assembledCatalogsDir = layout.buildDirectory.dir("livery/catalogs")
val assembleLiveryCatalogs = tasks.register<Sync>("assembleLiveryCatalogs") {
    group = "livery"
    description = "Each series' catalog, phone and Wear designs, into build/livery/catalogs/<series>/."
    dependsOn("captureLiveryCatalog", ":livery:wear-designs:captureWearDesigns")
    from(capturedCatalogsDir)
    from(rootProject.layout.projectDirectory.dir("livery/wear-designs/build/livery/wear"))
    into(assembledCatalogsDir)
}

// The plugin's own buildLiveryCatalog builds one catalog; this module captures one per series, which
// buildLiveryChannels here and :livery:android's buildLiveryCatalog<Series> build.
tasks.named("buildLiveryCatalog") { enabled = false }

tasks.register<JavaExec>("renderLiveryCatalog") {
    group = "livery"
    description = "Renders every Confetti design's previews into build/livery/renders/."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("dev.johnoreilly.confetti.livery.GenerateCatalogKt")
    val source = catalogsDir.asFile.absolutePath
    val catalogs = layout.buildDirectory.dir("livery/render-catalogs")
    val renders = layout.buildDirectory.dir("livery/renders")
    inputs.dir(catalogsDir)
    outputs.dirs(catalogs, renders)
    outputs.cacheIf { true }
    doFirst { renders.get().asFile.deleteRecursively() }
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(source, catalogs.get().asFile.absolutePath, renders.get().asFile.absolutePath)
    })
}

// Livery's publisher (`livery build`), to build each series into the static layout a channel
// serves: manifest.json, blobs/, assets/, previews/. The livery-templates workflow pushes the
// output to that branch; the app's debug builds read it from raw.githubusercontent.com.
val liveryCli: Configuration by configurations.creating

dependencies {
    liveryCli(platform(libs.livery.bom))
    liveryCli(libs.livery.publish)
}

val channelsDir = layout.buildDirectory.dir("livery-channels")

/** The id the channel's manifests are signed as, and the app's trusted key's file name. */
val LIVERY_KEY_ID = "confetti"


// `livery keygen`: a new signing key pair in build/livery-keys/. Once, by a maintainer: the .key
// (private) becomes the repository's LIVERY_SIGNING_KEY Actions secret and never leaves it; the
// .pub is committed as livery/android/signing/confetti.pub, which release builds trust.
tasks.register<JavaExec>("liveryKeygen") {
    group = "livery"
    description = "Generates the catalog signing key pair into build/livery-keys/ (see livery/android/README.md)."
    classpath = liveryCli
    mainClass.set("ee.schimke.livery.publisher.MainKt")
    val name = layout.buildDirectory.file("livery-keys/$LIVERY_KEY_ID").map { it.asFile.absolutePath }
    doFirst { File(name.get()).parentFile.mkdirs() }
    argumentProviders.add(CommandLineArgumentProvider { listOf("keygen", name.get()) })
    outputs.upToDateWhen { false }
}

val verifyLiveryChannels = tasks.register("verifyLiveryChannels") {
    group = "livery"
    description = "Checks every built channel's signature against the key release builds trust (`livery verify`)."
}

val buildLiveryChannels = tasks.register("buildLiveryChannels") {
    group = "livery"
    description = "Builds every series catalog with `livery build --inspect` into build/livery-channels/<series>/."
}

catalogsDir.asFile.listFiles { f -> f.isDirectory }.orEmpty().map { it.name }.sorted().forEach { series ->
    val task = tasks.register<JavaExec>("buildLiveryChannel${series.replaceFirstChar { it.uppercase() }}") {
        group = "livery"
        classpath = liveryCli
        mainClass.set("ee.schimke.livery.publisher.MainKt")
        val src = assembledCatalogsDir.map { it.dir(series) }
        val out = channelsDir.map { it.dir(series) }
        dependsOn(assembleLiveryCatalogs)
        inputs.dir(src)
        outputs.dir(out)
        // --serial: the commit time when CI passes it, so a rebuild of the same commit is the same
        // catalog; otherwise Livery's default (now). It must only grow per channel.
        val serial = providers.gradleProperty("livery.serial")
        // -Plivery.signingKey=<file>: sign each manifest (manifest.sig.json) with that private key
        // (`livery keygen`'s .key, the LIVERY_SIGNING_KEY secret in CI), as key id
        // -Plivery.keyId (default confetti). Release builds trust only that key's public half
        // (livery/android/signing/<key id>.pub). Without it the channel is unsigned, which only
        // debug builds accept.
        val root = rootProject.layout.projectDirectory
        val signingKey = providers.gradleProperty("livery.signingKey").map { root.file(it).asFile.absolutePath }
        val keyId = providers.gradleProperty("livery.keyId").orElse(LIVERY_KEY_ID)
        // The key file itself, so signing with another key (or none) rebuilds the channel.
        inputs.files(signingKey.map { listOf(it) }.orElse(emptyList())).withPropertyName("signingKey")
        doFirst { out.get().asFile.deleteRecursively() }
        argumentProviders.add(CommandLineArgumentProvider {
            listOf("build", src.get().asFile.absolutePath, out.get().asFile.absolutePath, "--inspect") +
                (serial.orNull?.let { listOf("--serial", it) } ?: emptyList()) +
                (signingKey.orNull?.let { listOf("--key", it, "--key-id", keyId.get()) } ?: emptyList())
        })
    }
    buildLiveryChannels.configure { dependsOn(task) }

    // `livery verify`: the built channel's signature checks out against the public key release
    // builds trust (livery/android/signing/<key id>.pub, or -Plivery.publicKey), so CI never
    // publishes a channel installed apps would refuse (a secret that isn't that key's pair).
    val verify = tasks.register<JavaExec>("verifyLiveryChannel${series.replaceFirstChar { it.uppercase() }}") {
        group = "livery"
        classpath = liveryCli
        mainClass.set("ee.schimke.livery.publisher.MainKt")
        dependsOn(task)
        val out = channelsDir.map { it.dir(series) }
        val root = rootProject.layout.projectDirectory
        val pub = providers.gradleProperty("livery.publicKey").map { root.file(it).asFile.absolutePath }
            .orElse(root.file("livery/android/signing/$LIVERY_KEY_ID.pub").asFile.absolutePath)
        val keyId = providers.gradleProperty("livery.keyId").orElse(LIVERY_KEY_ID)
        argumentProviders.add(CommandLineArgumentProvider {
            listOf("verify", out.get().asFile.absolutePath, "--pub", pub.get(), "--key-id", keyId.get())
        })
    }
    verifyLiveryChannels.configure { dependsOn(verify) }
}

// The pictures shared session links show (LinkImages), for the conferences on Confetti's own server
// (CONFETTI_SERVER for another). The link-images workflow runs it over the branch it publishes.
//   -Plinkimages.out=<dir>          kept between runs, only what changed is drawn
//   -Plinkimages.conference=<id>    one conference alone
tasks.register<JavaExec>("drawLinkImages") {
    group = "livery"
    description = "Draws each current session's link preview picture into build/link-images/<conference>/."
    dependsOn(buildLiveryChannels)
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("dev.johnoreilly.confetti.livery.LinkImagesMain")
    val root = rootProject.layout.projectDirectory
    val out = providers.gradleProperty("linkimages.out").map { root.file(it).asFile.absolutePath }
        .orElse(layout.buildDirectory.dir("link-images").map { it.asFile.absolutePath })
    val conference = providers.gradleProperty("linkimages.conference")
    val channels = channelsDir.map { it.asFile.absolutePath }
    argumentProviders.add(CommandLineArgumentProvider { listOfNotNull(channels.get(), out.get(), conference.orNull) })
    // The sessions are the server's: never up to date.
    outputs.upToDateWhen { false }
}

// ShaderExperimentTest and AudienceDesignsTest read the KotlinConf and base channels as the
// publisher builds them, to check what Livery's own selector picks from them (the shader template,
// its fallback, a design made for some conferences, the default design).
tasks.named<Test>("test") {
    dependsOn(buildLiveryChannels)
    systemProperty("livery.channels", channelsDir.get().asFile.absolutePath)
}
