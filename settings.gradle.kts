pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    // Google-hosted Maven Central mirror FIRST: it serves artifacts
    // directly, while repo.maven.apache.org intermittently redirects
    // some jars (e.g. kotlin-compiler-embeddable) to GitHub Releases,
    // whose downloads have been returning 504 (Nov 2026 CI outages).
    maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
    mavenCentral()
    gradlePluginPortal()
  }
  // The kotlin-dsl plugin marker lives only on the Plugin Portal,
  // whose m2 chain redirects to repo.maven.apache.org — which
  // rate-limits parallel CI jobs with HTTP 429 (2026-12-15: whole
  // emulator jobs died resolving kotlin-gradle-plugins-bom).
  // Map the plugin straight to its implementation module so it
  // resolves from the mirror above instead of the portal chain.
  resolutionStrategy {
    eachPlugin {
      if (requested.id.id == "org.gradle.kotlin.kotlin-dsl") {
        useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.21")
      }
    }
  }
}

// Build 1.2.54: the foojay-resolver-convention settings plugin
// was REMOVED. Nothing in this build requests a Java toolchain
// (no languageVersion/toolchain spec in any build script — the
// JDK is the one setup-java installs and Gradle itself runs on),
// so the plugin never provisioned anything; but resolving it from
// the Gradle Plugin Portal flaked repeatedly on 2026-11-27 (runs
// 45994691391 / 45996839756 / 45998922484 died in settings
// evaluation before any compilation), masquerading as build
// failures. Removing it deletes that failure class entirely.

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
    mavenCentral()
  }
}

rootProject.name = "Med Pro - Watani"

include(":app")

