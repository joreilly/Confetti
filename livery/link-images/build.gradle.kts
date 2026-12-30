import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Draws the picture a chat or a social site shows for a shared session link, with the conference's
// own Livery design: what the backend (:backend:service-graphql) serves as a session page's
// og:image. The designs come from the published catalogs (the livery-templates branch) at run
// time, as the apps' do, so a design change reaches link previews without a backend deploy.
plugins {
    kotlin("jvm")
    alias(libs.plugins.testballoon)
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(projects.livery.contracts)
    implementation(platform(libs.livery.bom))
    implementation(libs.livery.client)
    // Brings the player, and Skia's natives for every desktop platform.
    implementation(libs.livery.render)

    testImplementation(kotlin("test"))
    testImplementation(libs.testballoon.core)
}

// The key the Livery templates workflow signs the catalogs with: the same one release builds trust.
tasks.processResources {
    from(rootProject.layout.projectDirectory.file("livery/android/signing/confetti.pub")) { into("livery") }
}

// The tests draw with the channels as the publisher builds them from this checkout.
tasks.test {
    dependsOn(":livery:catalog:buildLiveryChannels")
    val channels = rootProject.layout.projectDirectory.dir("livery/catalog/build/livery-channels")
    inputs.dir(channels)
    systemProperty("livery.channels", channels.asFile.absolutePath)
}
