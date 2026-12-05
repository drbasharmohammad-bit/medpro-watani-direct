# ARCHITECTURE — Med Pro / Watani app

Verified against this tree on 2026-12-05 (branch `feature/davidson-course`,
HEAD `9d6a6b9`). Package root: `sy.medpro.watani` under
`app/src/main/java/sy/medpro/watani/` (544 Kotlin files in `main`).

## Layers

Single Gradle module `:app`, three conceptual layers by package:

- `ui/` — Jetpack Compose presentation. Feature packages sit directly
  under `ui/` (examples as they exist in the tree: `ui/quiz`, `ui/home`,
  `ui/library`, `ui/firstaid`, `ui/davidson`, `ui/cases`, `ui/clinical`,
  `ui/concepts`, `ui/simulator`, `ui/tools`, `ui/theme`, `ui/auth`,
  `ui/activation`, `ui/drawer`, `ui/viewmodel`, and the rest of the
  folders listed by `ls app/src/main/java/sy/medpro/watani/ui`).
- `ui/host/` — the Wave 5 host split: navigation and shell composition
  live here instead of in one monolithic activity file. Files as they
  exist: `TabHost.kt`, `DrawerHost.kt`, `DetailHost.kt`, `ChromeHost.kt`,
  `BackNavHost.kt`, `CasesHost.kt`, `GateBranchesHost.kt`,
  `GateDialogs.kt`, `TopicHost.kt`, `TransitionHosts.kt`,
  `UpdateHost.kt`, `SeasonalHost.kt`, `ReferralHost.kt`,
  `WhatsNewHost.kt`, `HostBundles.kt`, `DrawerActions.kt`,
  `SessionEffects.kt`, `ThemeModeState.kt`.
- `data/` — repositories, models, downloaders, caches and gateway
  clients. One repository family per content area, split across files
  (e.g. `WataniRepository.kt` with `WataniRepositoryQuestions.kt`,
  `WataniRepositorySections.kt`, `WataniRepositoryLibrary.kt`,
  `WataniRepositoryHlsMigration.kt`; `FirstAidRepository.kt` +
  `FirstAidRepositoryGetters.kt`; `CoursesRepository.kt`;
  `TipsRepository.kt`; `WataniPackRepository.kt`,
  `WataniLibraryRepository.kt`, `WataniSectionDownloadRepository.kt`,
  `WataniMediaDownloadRepository.kt`). Gateway access goes through the
  `WorkerActivationApi*` / `WorkerAppConfig*` / `WorkerGatewayTransport.kt`
  files in the same package.
- `security/` and `notify/` — small top-level packages beside `data/`
  and `ui/` (device-integrity/security helpers and notification code).

## Content loading

- Content is NOT bundled as data files in the APK and is never invented
  in code. It is downloaded from the content network
  (`watani-content.pages.dev/v1`) and, for gateway-restricted families,
  through the `watani-api` Worker; downloaded sections work fully
  offline afterwards.
- `data/BundledJsonContent.kt` (`object BundledJsonContent`) is the one
  deliberate exception to "not bundled": it parses the small JSON
  payloads that ARE shipped inside the app (bundled reference content),
  as opposed to the downloaded section trees the repositories manage.
  Do not generalise it into a content source for banks or sections.
- Download integrity and caching helpers live in `data/` beside the
  repositories (`EnvelopeCache.kt`, `PackDownloadManager.kt`,
  `CompleteLocalFile.kt`, `Blake2b.kt`, `BookletVerify.kt`, …).

## PDF reader

- One reader for the whole app. Engine: PDFium via
  `io.legere:pdfiumandroid` 2.0.3 (`data/PdfiumGate.kt`,
  `data/PdfiumTextEngine.kt`, `data/PdfiumWordGrouper.kt`) for both
  rendering and the text layer; PDFBox-Android 2.0.27.0
  (`data/PdfTextEngine.kt`) is the text-only fallback, gated by the
  policy in the Pdfium text-engine files. MuPDF is excluded (AGPL — see
  `docs/RELEASE_CHECKLIST.md`).
- Browsing is vertical; text highlighting is the only marking system.
- Device proof: `emulator-reader` job in `build-final.yml` running
  `scripts/run-reader-emulator-test.sh`
  (`sy.medpro.watani.reader.PdfiumReaderOpenTest`).

## Media

- Video/audio playback and downloads use Media3 (ExoPlayer) 1.5.1,
  including HLS; gateway-served and encrypted-HLS paths are the
  `data/GatewayHlsDataSource.kt`, `data/EncryptedHlsDataSource.kt`,
  `data/HlsPlaylistRewrite.kt` and `data/HlsTreeDownloader.kt` files.

## Toolchain (single source: `gradle/libs.versions.toml`)

| Item | Version (as pinned in the tree) |
|---|---|
| Gradle (wrapper `gradle/wrapper/gradle-wrapper.properties`) | 9.6.1 |
| Android Gradle Plugin (`agp`) | 9.5.3 |
| Kotlin (`kotlin`) | 2.3.21 |
| compileSdk / targetSdk / minSdk (`app/build.gradle.kts`) | 37.1 / 36 / 24 |
| Compose BOM | 2026.11.01 |
| Firebase BOM | 34.17.0 |
| Retrofit / OkHttp / Moshi | 2.12.0 / 4.10.0 / 1.15.2 |
| Media3 | 1.5.1 |
| PDFium Android / PDFBox-Android | 2.0.3 / 2.0.27.0 |
| detekt | 1.23.8 (pinned with the rationale recorded in `libs.versions.toml`) |
| Robolectric (unit-test runtime) | 4.16.1 |

Repository configuration (Google Maven Central mirror first, then
Maven Central and the Gradle Plugin Portal) is declared in
`settings.gradle.kts`; do not add project-level repositories
(`FAIL_ON_PROJECT_REPOS` is set).

## Testing shape

- Layer 1 static: gitleaks + `:app:lintRelease` + `:app:detekt`
  (config in `config/detekt/`).
- Layer 2 unit: `:app:testDebugUnitTest` (Robolectric + JUnit 4) with
  the JaCoCo coverage floor enforced by `:app:jacocoCoverageVerification`.
- Layer 3 integration: `:app:testDebugIntegrationUnitTest`, package
  `sy.medpro.watani.integration.*` inside `app/src/test`, offline test
  doubles only (no live gateway/content calls, no real student tokens —
  rules in `docs/RELEASE_CHECKLIST.md`).
- Instrumentation proofs: `app/src/androidTest`, one package per proof
  (`reader`, `bidi`, `clip`, `dark`, `coverage`, `minsdk`, `girl`,
  `seasonal`, `announce`, `conceptimg`, `proofs1271`,
  `conceptscomplete`), each driven in CI by its `scripts/run-*-emulator-test.sh`.
