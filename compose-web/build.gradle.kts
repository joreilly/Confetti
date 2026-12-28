@file:OptIn(ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsRootPlugin
import org.jetbrains.kotlin.gradle.targets.wasm.npm.WasmNpmExtension
import org.jetbrains.kotlin.gradle.targets.js.npm.LockFileMismatchReport

plugins {
    kotlin("multiplatform")
    id("kotlinx-serialization")
    id("org.jetbrains.compose")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.koin.compiler)
}

// kotlin-js-store/wasm/package-lock.json names the versions of Livery, Skiko, Coil and Ktor, so each
// update of those changes it, and Renovate can't rewrite it. By default that fails the build: warn and
// use the new one instead. `./gradlew kotlinWasmUpgradePackageLock` brings the committed file up to date.
rootProject.plugins.withType<WasmNodeJsRootPlugin> {
    rootProject.the<WasmNpmExtension>().apply {
        packageLockMismatchReport.set(LockFileMismatchReport.WARNING)
        packageLockAutoReplace.set(true)
    }
}

group = "com.example"
version = "1.0-SNAPSHOT"

kotlin {
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "confetti.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain {
            dependencies {
                implementation(libs.jetbrains.compose.ui)
                implementation(libs.jetbrains.compose.runtime)
                implementation(libs.jetbrains.compose.foundation)
                implementation(libs.jetbrains.compose.material3)
                implementation(libs.jetbrains.compose.components.resources)
                implementation(projects.shared)
                implementation(project.dependencies.platform(libs.kotlinx.serialization.bom))
                implementation(libs.kotlinx.serialization)
            }
        }
        wasmJsMain {
            dependencies {
                // The schedule grid's cards: Confetti's Livery designs, played in the app's canvas
                // (LiverySchedule.kt).
                implementation(projects.livery.contracts)
                implementation(project.dependencies.platform(libs.livery.bom))
                implementation(project.dependencies.platform(libs.rc.players.bom))
                implementation(libs.livery.client)
                implementation(libs.livery.compose)
                implementation(libs.livery.compose.material3)
                implementation(project.dependencies.platform(libs.kotlinx.serialization.bom))
                implementation(libs.kotlinx.serialization)
                // The assistant's cards: A2UI, drawn with Confetti's Livery designs (a2ui-cards.mjs).
                implementation(npm("@yschimke/livery-a2ui", libs.versions.livery.get()))
                // The versions livery-a2ui pins, imported directly by a2ui-cards.mjs: another copy
                // would register A2UI's elements twice.
                implementation(npm("@a2ui/lit", "0.15.0"))
                implementation(npm("@a2ui/web_core", "0.15.0"))
                // What the basic catalog's Text and Icon need: Markdown, and the font of its icon names.
                implementation(npm("markdown-it", "15.2.1"))
                implementation(npm("@fontsource/material-icons", "5.3.1"))
                // The font the app draws with, for the cards the page draws.
                implementation(npm("@fontsource-variable/roboto", "5.3.1"))
            }
        }
    }
}

dependencies {
    // haze (blur effect, used by :shared) pulls cache4k 0.13.0 -> stately-*-wasm 2.0.6, whose
    // legacy "-wasm" artifacts depend on kotlin-stdlib-wasm:1.9.10. That collides with the
    // project's kotlin-stdlib-wasm-js and fails wasmJs linking with a duplicate klib error.
    // Newer cache4k/stately publish a proper wasmJs variant with no such legacy artifact.
    constraints {
        add("wasmJsRuntimeClasspath", libs.cache4k)
        add("wasmJsRuntimeClasspath", libs.stately.common)
        add("wasmJsRuntimeClasspath", libs.stately.isolate)
        add("wasmJsRuntimeClasspath", libs.stately.iso.collections)
    }
}
