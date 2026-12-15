// buildSrc is built as its own build before the root settings
// pluginManagement applies, so without this file its kotlin-dsl
// plugin dependencies resolve through the Gradle Plugin Portal
// chain onto repo.maven.apache.org — which rate-limits parallel
// CI jobs with HTTP 429 (observed 2026-12-15, runs 49610205622 /
// 49617393412 / 49627876252). Route buildSrc plugin resolution
// through the Google-hosted Maven Central mirror first, exactly
// like the root settings.gradle.kts.
pluginManagement {
  repositories {
    maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
    mavenCentral()
    gradlePluginPortal()
  }
}
