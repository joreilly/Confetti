// TestBalloon with Koin, for the tests of every app (see KoinFixture.kt).
plugins {
    kotlin("jvm")
    alias(libs.plugins.testballoon)
}

configureCompilerOptions()

dependencies {
    api(platform(libs.koin.bom))
    api(libs.koin.core)
    api(libs.testballoon.core)

    testImplementation(kotlin("test"))
}
