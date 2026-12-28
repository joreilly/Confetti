import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// A prototype: a place in the app for cards the server and the catalog decide on, of kinds the app
// was released without (README.md). Used by no app. The app's half is src/main; the cards are only in
// src/test, with the catalog that has them.
plugins {
    kotlin("jvm")
    id("kotlinx-serialization")
    id("org.jetbrains.compose")
    alias(libs.plugins.compose.compiler)
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(projects.shared)
    implementation(platform(libs.livery.bom))
    implementation(libs.livery.compose)
    implementation(libs.livery.projection)
    implementation(platform(libs.kotlinx.serialization.bom))
    implementation(libs.kotlinx.serialization)
    implementation(compose.desktop.currentOs)

    testImplementation(kotlin("test"))
    // The catalog: its designs, and what builds and signs it.
    testImplementation(libs.livery.capture.cmp)
    testImplementation(libs.livery.publish)
    // The tests run Confetti's own server.
    testImplementation(projects.backend.serviceGraphql)
    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(libs.spring.boot.starter.webflux)
    testImplementation(compose.desktop.uiTestJUnit4)
}

tasks.test {
    // Where the test leaves pictures of what it drew.
    val pictures = layout.buildDirectory.dir("pictures")
    outputs.dir(pictures)
    systemProperty("cards.pictures", pictures.get().asFile.absolutePath)
    testLogging { showStandardStreams = true }
}
