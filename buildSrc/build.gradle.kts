// D-22a (Wave 5): buildSrc hosts the C1 file-length gate as a real
// task class (buildsrc.VerifyFileLengthTask) — the permanent cure
// recorded as build debt when the gate landed as a script task in
// 1.2.70 C1 (its script-capturing action could not be serialized by
// Gradle's configuration cache).
//
// The `kotlin-dsl` plugin is the lightest standard shape for a
// Kotlin buildSrc: it is bundled with the Gradle distribution
// itself (no plugin-portal resolution, no version to pin here) and
// puts the Gradle API + the distribution's Kotlin stdlib on the
// compile classpath. The task class uses ONLY that surface (Gradle
// API + Kotlin stdlib), so buildSrc adds no external dependency
// beyond what the Gradle distribution already carries.
plugins {
  `kotlin-dsl`
}

repositories {
  // Google-hosted Maven Central mirror first (see
  // buildSrc/settings.gradle.kts): repo.maven.apache.org
  // rate-limits parallel CI jobs with HTTP 429.
  maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
  mavenCentral()
}
