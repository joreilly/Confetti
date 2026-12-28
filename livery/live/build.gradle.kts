import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// A prototype: the sessions list as a Livery card over Apollo's cache (README.md). In the build only
// with -Pconfetti.livery (settings.gradle.kts), and used by no app.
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
    implementation("ee.schimke.composeai:livery-live")
    implementation(platform(libs.kotlinx.serialization.bom))
    implementation(libs.kotlinx.serialization)
    implementation(compose.desktop.currentOs)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(compose.desktop.uiTestJUnit4)
}

tasks.test {
    // Where the test leaves pictures of what it played.
    val pictures = layout.buildDirectory.dir("pictures")
    outputs.dir(pictures)
    systemProperty("live.pictures", pictures.get().asFile.absolutePath)
    testLogging { showStandardStreams = true }
}
