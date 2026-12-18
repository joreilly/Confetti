// Explicit root project name for the included build. Without it Gradle warns that the
// generated type-safe project accessors depend on the checkout folder name, which changes
// the build-logic buildscript classpath across machines/CI and breaks build-cache reuse.
rootProject.name = "build-logic"

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

pluginManagement {
    listOf(repositories, dependencyResolutionManagement.repositories).forEach {
        it.apply {
            google {
                content {
                    includeGroupByRegex(".*google.*")
                    includeGroupByRegex(".*android.*")
                }
            }
            // Google's mirror of Maven Central first: CI runners share IPs and Central answers them
            // with 429 Too Many Requests. Central itself stays as the fallback.
            maven("https://maven-central.storage-download.googleapis.com/maven2/") {
                name = "MavenCentralGoogleMirror"
            }
            mavenCentral()
            gradlePluginPortal()
//            maven("https://galak.mbonnin.net/.m2/snapshots/")
        }
    }
}
