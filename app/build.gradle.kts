import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
  // Phase-2 hardening (Nov 2026): Crashlytics symbol/mapping upload
  // wiring for release builds (firebase-crashlytics via the BoM).
  alias(libs.plugins.crashlytics)
  // Full-audit phase 0 (21 Nov 2026): detekt static analysis gate
  // (baseline-frozen legacy findings; NEW findings fail CI) and
  // JaCoCo unit-test coverage measurement (baseline announced, no
  // imposed target in the first round — audit program §0).
  alias(libs.plugins.detekt)
  id("jacoco")
}

android {
  namespace = "sy.medpro.watani"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "sy.medpro.watani"
    minSdk = 24
    targetSdk = 36
    // Release diary for 1.2.19–1.2.57 moved to BUILD_STATUS.md
    // (1.2.70 C10: the build file describes the present only).
    versionCode = 74348
    versionName = "1.2.73-private"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Private-test build (1.2.73-private, owner-only): the
  // "distribution" dimension splits the build into the production
  // flavor (TEST_CONTENT_HOST blank — every host exactly as
  // before) and the privateTest flavor, whose section fetches for
  // the test-host prefixes read from the test content host
  // (AppEndpoints.TEST_CONTENT_ORIGIN / WataniRepository).
  // Production builds are unaffected: same hosts, same manifest,
  // same gateway. The privateTestRelease variant uses the release
  // signing config, so CI's pinned-certificate check still
  // applies to the private APK.
  flavorDimensions += "distribution"
  productFlavors {
    create("production") {
      dimension = "distribution"
      buildConfigField("String", "TEST_CONTENT_HOST", "\"\"")
    }
    create("privateTest") {
      dimension = "distribution"
      buildConfigField("String", "TEST_CONTENT_HOST", "\"https://watani-test.pages.dev\"")
    }
  }

  // Stable signing key (30 Oct 2026): CI restores ONE keystore from the
  // WATANI_* GitHub secrets and signs every build with it, so all builds
  // share one signature — updates install over the old version and the
  // Firebase SHA-1 never changes again. Without the env vars (local
  // builds) it falls back to the classic debug credentials. The old
  // per-run fresh keystore is gone: it made every build a "different
  // app" (fresh install + new fingerprint every time).
  signingConfigs {
    // Release uses the SAME restored keystore as debug (one stable
    // signature for every build, so the Firebase SHA-1 never changes and
    // updates install over the old version). The old my-upload-key.jks /
    // "upload" alias never existed on CI — a release built against it
    // would fail, or worse, sign with a different key.
    create("release") {
      storeFile = file("${rootDir}/debug.keystore")
      storeType = System.getenv("WATANI_KEYSTORE_TYPE") ?: "JKS"
      storePassword = System.getenv("WATANI_KEYSTORE_PASSWORD") ?: "android"
      keyAlias = System.getenv("WATANI_KEY_ALIAS") ?: "watani"
      keyPassword = System.getenv("WATANI_KEY_PASSWORD") ?: "android"
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storeType = System.getenv("WATANI_KEYSTORE_TYPE") ?: "JKS"
      storePassword = System.getenv("WATANI_KEYSTORE_PASSWORD") ?: "android"
      keyAlias = System.getenv("WATANI_KEY_ALIAS") ?: "androiddebugkey"
      keyPassword = System.getenv("WATANI_KEY_PASSWORD") ?: "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      // Phase-2 hardening (Nov 2026): R8 enabled with the keep-rule
      // set in proguard-rules.pro, which keeps every reflection-bound
      // surface this app actually uses (all Moshi DTO packages,
      // Retrofit interface, Firebase/GMS, Kotlin metadata). The rules
      // were prepared in Nov 2026 for exactly this switch; see the
      // header of proguard-rules.pro for the retained surfaces and
      // the phase-2 report for the verification status.
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  lint {
    // 1.2.18 (Nov 2026): the 48 NewApi java.time-on-minSdk-24 errors
    // are FIXED AT THE ROOT by core library desugaring (below), so
    // their entries were removed from lint-baseline.xml — lint now
    // verifies the desugared java.time paths for real. The baseline
    // freezes only the known UnsafeOptInUsageError detector blind
    // spots around media3 opt-in markers (7 entries, all in
    // VideoPlayerScreen.kt — the @OptIn annotation itself, the
    // same-module DataSource Factory calls, and since 1.2.31 the
    // 5-retry load-error policy, whose usages ARE covered by the
    // composable's @OptIn and compile cleanly) plus 1 WrongConstant.
    // Any NEW lint error fails the CI lint step; warnings never
    // fail it.
    baseline = file("lint-baseline.xml")
  }
  compileOptions {
    // Core library desugaring (1.2.18): java.time & friends are used
    // on core paths (FocusTimerEngine, OfflineStudyVault,
    // WorkerActivationApi, home dashboard...) while minSdk is 24 —
    // without desugaring those classes do not exist on Android 7
    // (API 24/25) and the app dies with NoClassDefFoundError.
    // Desugaring rewrites them to the bundled j$.* backport, so
    // API 24/25 run the same code as newer devices. minSdk stays 24.
    isCoreLibraryDesugaringEnabled = true
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  // 1.2.70 Z2: BouncyCastle's post-quantum resource tree out of
  // the APK. Identification: no source file in this app references
  // org.bouncycastle at all (full-tree grep = 0) — bcprov arrives
  // TRANSITIVELY (it is not declared in libs.versions.toml; the
  // carrier is the PDFBox security chain), and R8 cannot shrink
  // it because the weight is not classes but PARAMETER RESOURCES
  // (~8.0MB: SIKE ~4.4MB + Picnic ~3.5MB of .properties under
  // org/bouncycastle/pqc/). The app uses no PQC algorithm, ever,
  // so only that resource tree is excluded from packaging. Every
  // BC class and every non-PQC resource stays: any transitive
  // runtime user of BouncyCastle core (e.g. PDF encryption in the
  // fallback reader) is untouched, and the reader/signature test
  // suites in CI prove those paths after the strip. Final figure
  // is the supervisor's APK measurement, per the plan.
  packaging {
    resources {
      excludes += "org/bouncycastle/pqc/**"
    }
  }

  // 1.2.70 Z3 (mechanism corrected during the release run): PDFBox's
  // CJK CMaps are excluded at packaging time via aapt's asset-ignore
  // pattern — the same prefix list the original implementation used
  // (Adobe-CNS1/GB1/Japan1/Korea1, UniCNS/UniGB/UniJIS/UniKS and the
  // encoding-specific maps, ~3.4MB). The first implementation hooked
  // a script doLast onto the merge*Assets tasks; that made Gradle's
  // configuration cache fail to store ("cannot serialize Gradle
  // script object" on :app:mergeDebugAssets) and failed every CI
  // retry AFTER green test runs — run 46834983461. The aapt pattern
  // is the platform mechanism for exactly this, touches no task,
  // and the strip is proven on the packaged APK itself. The aapt
  // default ignore list is preserved verbatim at the head of the
  // pattern. Identity and Latin CMaps — everything Arabic/English
  // extraction resolves through — are kept.
  androidResources {
    ignoreAssetsPattern =
      "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~" +
      ":Adobe-CNS1*:Adobe-GB1*:Adobe-Japan1*:Adobe-Korea1*" +
      ":UniCNS*:UniGB*:UniJIS*:UniKS*:HKscs*:Hbc*:GB-*:GBK*:GBpc*" +
      ":CNS-EUC*:ETen*:ETHK*:B5-*:B5pc*:KSC-*:KSCpc*:EUC-JP*" +
      ":90ms*:90pv*:83pv*:Add-*:Ext-*:RKSJ*:Katakana*:Hiragana*:Hankaku*"
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.converter.moshi)
  // Core library desugaring runtime (1.2.18) — pairs with
  // isCoreLibraryDesugaringEnabled above; ships the j$.* backport of
  // java.time etc. inside the APK for API 24/25 devices.
  coreLibraryDesugaring(libs.desugar.jdk.libs)
  // firebase-ai was removed in 1.2.18: the in-app assistant is frozen
  // and the SDK had zero call sites in the source (verified by search)
  // — it only added APK weight and surface.
  implementation(libs.firebase.appcheck.recaptcha)
  // App Check debug provider is a DEBUG-only aid: it must never ship
  // in a release build (unified fixes package, Nov 2026).
  debugImplementation(libs.firebase.appcheck.debug)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.messaging)
  // Phase-2 hardening (Nov 2026): Crashlytics (version via the BoM)
  // and EncryptedSharedPreferences for the activation token store.
  implementation(libs.firebase.crashlytics)
  implementation(libs.androidx.security.crypto)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.exoplayer.hls)
  // PDF text layer only (build 1.2.37): word boxes, search and the
  // book outline for the internal reader. Page RENDERING stays on
  // android.graphics.pdf.PdfRenderer — PDFBox is never asked to draw.
  implementation(libs.pdfbox.android)
  // PDF rendering + text engine (build 1.2.52): PDFium via
  // PdfiumAndroidKt (Apache 2.0) replaces PdfRenderer as the
  // unified reader's engine — rendering AND the FPDFText text
  // layer — and PDFBox stays on as the text-layer fallback only.
  // MuPDF was rejected for this role: its AGPL licence is
  // incompatible with a closed commercial app (research report
  // 24 Nov 2026, pdf-reader-techniques-2026-11-24).
  implementation(libs.pdfium.android)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.moshi.kotlin)
  implementation(libs.lottie.compose)
  implementation(libs.okhttp)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}

// ---------------------------------------------------------------------------
// PDFium metadata gate (build 1.2.52): PdfiumAndroidKt 2.0.1 is
// compiled with Kotlin 2.3, so its classes carry metadata version
// 2.3 while this project compiles with Kotlin 2.1 — without this
// flag the compiler refuses the library's classes outright
// ("binary version of its metadata is 2.3.0, expected 2.1.0").
// The reader consumes only the library's plain class/method API
// (no inline or Kotlin-specific surface), whose metadata layout
// the 2.1 reader parses unchanged once the version gate is off.
// ---------------------------------------------------------------------------
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
  compilerOptions {
    freeCompilerArgs.add("-Xskip-metadata-version-check")
  }
}

// ---------------------------------------------------------------------------
// Full-audit phase 0 (21 Nov 2026): detekt gate + JaCoCo measurement.
//
// detekt runs with the default rule set on top of the built-in config
// (buildUponDefaultConfig). Every finding that exists today is frozen
// in config/detekt/baseline.xml (generated once by the
// detekt-baseline workflow); any NEW finding fails the CI detekt step,
// mirroring the lint-baseline pattern this project already uses.
// ---------------------------------------------------------------------------
// ---------------------------------------------------------------------------
// 1.2.70 C1: the 800-line soft cap for Kotlin files, enforced as
// part of the detekt gate. detekt 1.23 core has NO file-length
// rule (LargeClass measures a class, TooManyFunctions counts
// functions — neither is a file's line count), so the cap runs as
// this verification task wired INTO the detekt task: CI's detekt
// step cannot pass while it fails. Semantics mirror the detekt
// baseline exactly: files already over the cap when the gate
// landed are frozen at their counts in
// config/file-length-baseline.txt (shrink freely, never grow),
// and any NEW file over 800 lines fails outright.
// ---------------------------------------------------------------------------
val verifyFileLength = tasks.register("verifyFileLength") {
  description = "C1 gate: no Kotlin file over 800 lines unless frozen in config/file-length-baseline.txt."
  // This script-defined task's action captures script state, which
  // Gradle's configuration cache cannot serialize ("cannot
  // serialize Gradle script object" — it failed the detekt step's
  // cache store in CI run 46837040092 even when the gate itself
  // passed). Declaring the incompatibility makes Gradle skip the
  // cache for invocations containing this task instead of failing
  // them; the gate's behaviour is unchanged. A buildSrc task class
  // is the permanent cure and is recorded as build debt.
  notCompatibleWithConfigurationCache(
    "C1 gate is a script task with a script-capturing action; buildSrc class is the recorded permanent cure"
  )
  val baselineFile = rootProject.file("config/file-length-baseline.txt")
  inputs.file(baselineFile)
  inputs.files(fileTree("src/main/java") { include("**/*.kt") })
  inputs.files(fileTree("src/test/java") { include("**/*.kt") })
  doLast {
    val cap = 800
    val frozen = baselineFile.readLines()
      .map { it.trim() }
      .filter { it.isNotEmpty() && !it.startsWith("#") }
      .associate { line ->
        val parts = line.split(Regex("\\s+"), limit = 2)
        parts[1].trim() to parts[0].toInt()
      }
    val violations = mutableListOf<String>()
    listOf("src/main/java", "src/test/java").forEach { root ->
      fileTree(root) { include("**/*.kt") }.files.forEach { f ->
        val rel = f.toRelativeString(projectDir.parentFile)
        val lines = f.readLines().size
        val allowed = frozen[rel]
        if (lines > cap && (allowed == null || lines > allowed)) {
          violations += "$rel: $lines lines (cap $cap" +
            (allowed?.let { ", frozen at $it" } ?: ", not in the C1 baseline") + ")"
        }
      }
    }
    if (violations.isNotEmpty()) {
      throw GradleException(
        "C1 file-length gate failed — split the file or (for a " +
          "pre-existing giant only) re-freeze its count in " +
          "config/file-length-baseline.txt:\n" + violations.joinToString("\n")
      )
    }
  }
}

detekt {
  buildUponDefaultConfig = true
  parallel = true
  baseline = file("$rootDir/config/detekt/baseline.xml")
  source.setFrom("src/main/java", "src/test/java")
  reports {
    html.required.set(true)
    xml.required.set(true)
    txt.required.set(true)
  }
}

// 1.2.70 Z3 lives in the android block above (androidResources
// ignoreAssetsPattern): pdfbox-android ships the full Adobe CMap
// collection under assets/com/tom_roush/pdfbox/resources/cmap and
// the CJK collections can never serve this app's Arabic/English
// medical PDFs — PDFBox here is the text-layer FALLBACK only, and
// Arabic/Latin documents resolve through Identity and the Latin
// CMaps, which are all kept. A CJK-encoded PDF would lose its
// fallback text extraction — accepted and recorded: no such
// document exists in the library, and the primary text engine
// (PDFium) is untouched by this.

// JaCoCo coverage over the CI unit-test run. Measurement only in this
// round: the baseline percentage is announced in the audit execution
// log; no coverage target is imposed until the audit's phase 2.
tasks.register<JacocoReport>("jacocoTestReport") {
  // 1.2.73-private: the "distribution" flavor dimension renames
  // the per-variant unit-test task — testDebugUnitTest no longer
  // exists; the suite runs against the production flavor.
  dependsOn(tasks.named("testProductionDebugUnitTest"))
  reports {
    xml.required.set(true)
    html.required.set(true)
  }
  // AGP 9's built-in Kotlin moves class output between releases, so
  // instead of guessing directories: every .class under the build
  // dir (minus generated/resource classes) and every .exec the test
  // run produced. Two earlier exact-path wirings produced empty
  // reports (CI runs 44900023891 / 44901131830 — audit phase 0); the
  // doFirst diagnostic prints what was actually found.
  classDirectories.setFrom(
    fileTree(layout.buildDirectory.get().asFile) {
      include("**/*.class")
      exclude(
        "**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/Manifest*.*",
        "**/*_Factory.*", "**/*_MembersInjector.*", "**/Dagger*.*",
        "**/res/**", "**/tmp/**/mockable*"
      )
    }
  )
  sourceDirectories.setFrom(files("src/main/java"))
  executionData.setFrom(
    fileTree(layout.buildDirectory.get().asFile) { include("**/*.exec") }
  )
  doFirst {
    println("JaCoCo audit diagnostic: exec files = ${executionData.files}")
    println("JaCoCo audit diagnostic: class files found = ${classDirectories.files.size}")
  }
}

// C1: the file-length gate rides the detekt task (see above).
tasks.named("detekt") { dependsOn(verifyFileLength) }
