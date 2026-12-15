// buildSrc resolves its kotlin-dsl plugin in its own build
// scope. Map the plugin to its implementation module so it
// resolves from the Google-hosted Maven Central mirror instead
// of the Plugin Portal chain onto repo.maven.apache.org, which
// rate-limits parallel CI jobs with HTTP 429 (2026-12-15).
pluginManagement {
  repositories {
    maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
    mavenCentral()
    gradlePluginPortal()
  }
  resolutionStrategy {
    eachPlugin {
      if (requested.id.id == "org.gradle.kotlin.kotlin-dsl") {
        useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.21")
      }
    }
  }
}
