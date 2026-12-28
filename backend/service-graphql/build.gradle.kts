import com.gradleup.tapmoc.configureJavaCompatibility
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
  id("org.jetbrains.kotlin.jvm")
  id("org.jetbrains.kotlin.plugin.spring")
  id("org.jetbrains.kotlin.plugin.serialization")
  id("org.springframework.boot")
  id("com.google.devtools.ksp")
  id("net.mbonnin.galak")
  alias(libs.plugins.testballoon)
}

configureJavaCompatibility(17)

dependencies {
  implementation(platform(libs.kotlinx.coroutines.bom))
  implementation(platform(libs.kotlinx.serialization.bom))
  implementation(platform(libs.okhttp.bom))
  implementation(platform(libs.spring.boot.bom))

  implementation(libs.spring.boot.starter.webflux)
  implementation(libs.galak.spring)
  implementation(libs.apollo.execution)
  implementation(libs.galak.apollo.reporting)
  implementation(libs.kotlinx.datetime)
  implementation(libs.kotlinx.serialization)
  implementation(libs.bare.graphQL)
  implementation(projects.backend.datastore)
  // The shared session links' preview pictures.
  implementation(projects.livery.linkImages)
  implementation(libs.okhttp)
  implementation(libs.reflect)
  implementation(libs.xoxo)
  implementation(libs.apollo.tooling)
  implementation(libs.apollo.annotations)
  implementation(libs.firebase.admin)
  implementation(libs.kotlinx.coroutines.reactor)

  implementation(libs.scrimage.core)
  implementation(libs.scrimage.filters)

  testImplementation(libs.junit)
  testImplementation(libs.kotlin.test)
  testImplementation(libs.testballoon.core)
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

springBoot {
  mainClass.set("dev.johnoreilly.confetti.backend.MainKt")
}

galak {
  service("service") {
    schemaFile.set(file("../../shared/src/commonMain/graphql/schema.graphqls"))
  }
}
configureDeploy("graphql", "dev.johnoreilly.confetti.backend.MainKt", dockerfile = "Dockerfile")

tasks.configureEach {
  if (name == "kspTestKotlin") {
    /**
     * Running KSP on tests fails with '[ksp] No '@GraphQLQuery' class found'
     * Disable that
     */
    enabled = false
  }
}

// Not how the service is deployed (configureDeploy above is), and it can't be built: it keeps every
// dependency in one folder, and Compose has jars of the same name in two groups.
tasks.named("bootJar") { enabled = false }
