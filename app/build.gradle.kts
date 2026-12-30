import buildsrc.VerifyFileLengthTask
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification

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
  compileSdk { version = release(37) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "sy.medpro.watani"
    minSdk = 24
    targetSdk = 36
    // Release diary for 1.2.19–1.2.57 moved to BUILD_STATUS.md
    // (1.2.70 C10: the build file describes the present only).
    versionCode = 74390
    versionName = "1.2.114"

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
    // were FIXED AT THE ROOT by core library desugaring (below).
    // D-20 (Wave 1, Dec 2026): the lint baseline is DELETED — its
    // last 8 entries are closed: the 1 WrongConstant at the root
    // (LineBreaker.BREAK_STRATEGY_HIGH_QUALITY in ShareCardRenderer),
    // and the 7 media3 UnsafeOptInUsageError entries by (i)
    // extracting every unstable usage in VideoPlayerScreen.kt out
    // of the composable's remember/AndroidView lambdas into plain
    // @OptIn functions (buildVideoPlayer / createPlayerView), and
    // (ii) declaring the project's media3 opt-in formally in
    // app/lint.xml — the remedy the detector's own explanation
    // documents, made necessary by its proven blind spot (run
    // 47027145397: it flags even @OptIn annotation lines for this
    // marker). The check stays at error severity for every other
    // opt-in marker. Lint now runs baseline-free: any lint error
    // fails the CI lint step; warnings never fail it.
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
  // 1.2.112: AndroidPdfViewer (zacharee fork, Apache 2.0) — the
  // ready-made reader surface for plain reading; dashboard ink
  // stays ours. MuPDF remains rejected (AGPL).
  implementation(libs.android.pdf.viewer)
  implementation(libs.kotlinx.coroutines.android)
  // 1.2.114: SQLite مدمج مع FTS5 لبحث الأسئلة أوفلاين —
  // SQLite النظام لا يحمل وحدة FTS5 (ثبت بمحاكي الإثبات).
  implementation("com.github.requery:sqlite-android:3.50.4")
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
  // 1.2.72: the four Layer-3 Robolectric classes raise Espresso's
  // idling-policy timeouts in @BeforeClass (diagnosed AppNotIdle /
  // ComposeTimeout harness failures on loaded CI runners — run
  // 46999699041). Espresso must therefore be on the UNIT-test compile
  // classpath too, not only androidTest's (its absence is what broke
  // 56d44d9's compile in run 46987813711).
  testImplementation(libs.androidx.espresso.core)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}

// ---------------------------------------------------------------------------
// PDFium metadata gate — RETIRED in D-22b (Wave 5). Build 1.2.52
// needed -Xskip-metadata-version-check because PdfiumAndroidKt
// 2.0.1 is compiled with Kotlin 2.3 (metadata 2.3) while the
// project compiled with Kotlin 2.1. The project now compiles with
// Kotlin 2.3.21 and Pdfium is at 2.0.3 (same Kotlin 2.3 metadata),
// so the gate's reason no longer exists and the flag is gone: the
// compiler's metadata check is back ON for every dependency. If a
// future dependency arrives carrying metadata newer than the
// project's Kotlin, the compile error names that module — re-add
// the flag only then, with the module named here.
// ---------------------------------------------------------------------------

// ---------------------------------------------------------------------------
// Full-audit phase 0 (21 Nov 2026): detekt gate + JaCoCo measurement.
//
// detekt runs with the default rule set on top of the built-in config
// (buildUponDefaultConfig). Every finding that exists today is frozen
// in config/detekt/baseline.xml (generated once by the
// detekt-baseline workflow); any NEW finding fails the CI detekt step.
// (The lint baseline this once mirrored was deleted in D-20 — lint
// runs baseline-free; the detekt baseline remains as its own gate.)
// ---------------------------------------------------------------------------
// ---------------------------------------------------------------------------
// 1.2.70 C1: the 800-line soft cap for Kotlin files, enforced as
// part of the detekt gate. detekt 1.23 core has NO file-length
// rule (LargeClass measures a class, TooManyFunctions counts
// functions — neither is a file's line count), so the cap runs as
// this verification task wired INTO the detekt task: CI's detekt
// step cannot pass while it fails. Any file over 800 lines fails
// outright.
//
// D-22a (Wave 5): the gate is implemented by the buildSrc task
// class buildsrc.VerifyFileLengthTask — the permanent cure
// recorded when the gate landed. The original script task's
// action captured script state, which Gradle's configuration
// cache cannot serialize ("cannot serialize Gradle script
// object" — it failed the detekt step's cache store in CI run
// 46837040092 even when the gate itself passed), so it had to
// declare notCompatibleWithConfigurationCache. The task class
// declares its inputs instead (@InputFiles source trees), so
// the declaration is gone and the gate's behaviour is
// byte-identical: same cap, same violation and failure messages.
//
// Wave-5 exit (D-16 closed): the frozen-counts file the gate
// landed with (config/file-length-baseline.txt — files already
// over the cap were frozen at their counts, shrink freely, never
// grow) is DELETED: every Kotlin file is now at or under the
// cap, so the freeze set is empty. The task's baseline input is
// optional and is deliberately not set here; an absent baseline
// means an empty freeze set and the 800-line cap stands alone.
// ---------------------------------------------------------------------------
val verifyFileLength = tasks.register<VerifyFileLengthTask>("verifyFileLength") {
  description = "C1 gate: no Kotlin file over 800 lines."
  mainSources.from(fileTree("src/main/java") { include("**/*.kt") })
  testSources.from(fileTree("src/test/java") { include("**/*.kt") })
  rootDirectory.set(rootProject.layout.projectDirectory)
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

// JaCoCo coverage over the CI unit-test run. Measurement began in
// audit phase 0; since Wave-4 D-12 (3 Dec 2026) the measured baseline
// is enforced as a floor by jacocoCoverageVerification below.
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

// Wave-4 D-12 (3 Dec 2026): JaCoCo coverage FLOOR. Measured from the
// decisive run 47039319775's own jacocoTestReport.xml: LINE covered
// 8,622 / missed 46,396 = 15.68%. The floor is set at 14% — the
// measured value minus a documented ~1.7pt margin for run-to-run
// jitter — so coverage can only ratchet up from here; any drop below
// the floor fails the CI unit-test step that invokes this task.
//
// D-22b recalibration (5 Dec 2026): on the new toolchain, run
// 47486744227's own jacocoTestReport.xml measures LINE covered
// 8,852 / 63,731 total = 13.89%, with all 797 unit tests green. This
// is NOT a coverage regression: covered lines did not fall (tests
// grew 783 -> 797, all green); the denominator grew (~55.5K ->
// 63.7K) because Kotlin 2.3.21 bytecode and the newer BOM emit more
// countable lines — the measuring ruler changed with the toolchain.
// Applying the exact Wave-4 logic (measured value minus the same
// ~1.7pt margin) to the new measurement gives a floor of 12%.
tasks.register<JacocoCoverageVerification>("jacocoCoverageVerification") {
  dependsOn(tasks.named("jacocoTestReport"))
  violationRules {
    rule {
      limit {
        counter = "LINE"
        value = "COVEREDRATIO"
        minimum = "0.12".toBigDecimal()
      }
    }
  }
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
}

// C1: the file-length gate rides the detekt task (see above).
tasks.named("detekt") { dependsOn(verifyFileLength) }

// ---------------------------------------------------------------------------
// Wave-5 flake cure #2 — STRUCTURAL ISOLATION of the Layer-3
// integration package (diagnosed from CI run 47103375266, all three
// attempts of the unit step; local log /tmp/buildjob_47103375266.log
// and the preserved XML under /tmp/run47103375266).
//
// The mechanism, proven from that run's own records, is cross-class
// contamination inside ONE shared test JVM:
//  1. This build file configured NO forking at all (the only
//     testOptions line is isIncludeAndroidResources), so Gradle's
//     default forkEvery=0 ran all 783 tests / 135 classes in a
//     single JVM — and the 52 Robolectric integration classes
//     additionally share sandboxes/statics (Espresso's
//     IdlingPolicies are process-global; Robolectric reuses a
//     sandbox per @Config, and most of these classes share
//     sdk=[34] + w800dp-h1280dp).
//  2. The AppNotIdle failures are NOT intrinsic to the falling
//     screens: UpdateGate (UpdateGateIntegrationTest.kt:92),
//     WhatsNew (:106) and YearsOffline (:164) failed INSIDE
//     setContent's own waitForIdle — yet UpdateRequiredScreen and
//     WhatsNewScreen are provably static composables (no timer,
//     no infinite transition, no LaunchedEffect loop in their
//     production code). A static screen cannot keep Compose busy
//     for 22 million idle attempts on its own; the busy state
//     arrived from work leaked by classes that ran before it in
//     the shared JVM.
//  3. The falling SET rotates between attempts with ZERO assertion
//     failures anywhere: attempts 1+3 fell on Paywall / UpdateGate
//     / WhatsNew / YearsOffline, attempt 2 on TipsBack (x2) and
//     UworldBilingualToggle (x2) instead — and every one of those
//     classes passed in the attempts where it did not fall. A
//     per-screen defect cannot rotate; shared-state contamination
//     does exactly that. (In-repo precedent: IntegrationTestSupport
//     documents run 46872550076, where one class's leaked seasonal
//     entry burned the idle timeouts of UpdateGate / Uworld /
//     WhatsNew / YearsOffline — the same victim set.)
//  4. In attempts 2 and 3 the cluster follows QuizProgress's
//     OutOfMemoryError in the same JVM (its own cure — the
//     performScrollToIndex switch — is in QuizProgressIntegrationTest).
//
// Cure: the integration package runs in its OWN Test task with
// forkEvery = 1 — a fresh JVM per class, so no class can inherit
// another class's heap damage, leaked loopers/coroutines or global
// idling state — and is EXCLUDED from testDebugUnitTest so it no
// longer shares that JVM either. Every test and every assertion is
// unchanged; only the process topology changes. The CI unit step
// invokes both tasks plus the JaCoCo gates in one command, and
// jacocoTestReport is wired to depend on the integration task too,
// so the coverage floor keeps measuring the integration classes'
// exec data (its report collects **/*.exec, which includes this
// task's per-fork exec files).
// ---------------------------------------------------------------------------
// Wiring note (run 47111777399): AGP creates testDebugUnitTest in
// its own afterEvaluate, so any tasks.named() lookup at script
// evaluation time throws "Task with name 'testDebugUnitTest' not
// found". All wiring below therefore lives in afterEvaluate — the
// Android plugin's callback was registered first (plugins block),
// so the AGP task exists by the time this block runs.
afterEvaluate {
  // 1.2.73-private: the "distribution" flavor dimension renames the
  // AGP unit-test task to testProductionDebugUnitTest; the Layer-3
  // integration task below reuses that task's classes/classpath.
  val unitTest = tasks.named<Test>("testProductionDebugUnitTest").get()
  unitTest.exclude("sy/medpro/watani/integration/**")

  val testDebugIntegrationUnitTest = tasks.register<Test>("testDebugIntegrationUnitTest") {
    group = "verification"
    description =
      "Layer-3 integration tests (sy.medpro.watani.integration.*), " +
        "one fresh JVM per class (forkEvery = 1) — Wave-5 flake cure #2."
    testClassesDirs = unitTest.testClassesDirs
    classpath = unitTest.classpath
    // Compile parity with the AGP unit-test task: reuse its own task
    // dependencies (compile + resource processing) so this task also
    // works when invoked on its own (the Layer-3 CI step does that).
    dependsOn(unitTest.dependsOn)
    forkEvery = 1
    maxParallelForks = 1
    filter {
      includeTestsMatching("sy.medpro.watani.integration.*")
    }
    // Same reporting shape as the AGP task so the CI summary/upload
    // globs keep finding one XML per class.
    reports {
      junitXml.required.set(true)
      html.required.set(true)
    }
  }

  // The JaCoCo report (and through it the coverage floor) must run
  // AFTER the isolated integration task, or its exec data would be
  // missing from the measured coverage.
  tasks.named("jacocoTestReport") {
    dependsOn(testDebugIntegrationUnitTest)
  }
}
