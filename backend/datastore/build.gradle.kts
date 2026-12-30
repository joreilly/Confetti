import com.gradleup.tapmoc.configureJavaCompatibility

plugins {
  kotlin("multiplatform")
  alias(libs.plugins.testballoon)
}

configureJavaCompatibility(17)

kotlin {
  jvm()

  sourceSets {
    val commonMain by getting {
      dependencies {
        implementation(libs.kotlinx.datetime)
      }
    }
    val jvmMain by getting {
      dependencies {
        api(project.dependencies.platform(libs.google.cloud.bom))
        implementation(project.dependencies.platform(libs.kotlinx.serialization.bom))

        api(libs.google.cloud.datastore)
        implementation(libs.bare.graphQL)
        implementation(libs.kotlinx.serialization)
      }
    }

    val jvmTest by getting {
      dependencies {
        implementation(libs.kotlin.test)
        implementation(libs.testballoon.core)
      }
    }
  }
}
