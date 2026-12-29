// A stand-in for Confetti's server, for the tests that start an app (see FakeServer.kt).
plugins {
    kotlin("jvm")
    alias(libs.plugins.testballoon)
}

configureCompilerOptions()

dependencies {
    api(projects.shared)
    api(projects.testing.koin)

    testImplementation(kotlin("test"))
}
