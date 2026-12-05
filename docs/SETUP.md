# SETUP — Med Pro / Watani app

Verified against this tree on 2026-12-05 (branch `feature/davidson-course`,
HEAD `9d6a6b9`). Every command and file name below exists in the repo as
written.

## Environment

- Language/UI: Kotlin + Jetpack Compose, single module `:app`
  (`settings.gradle.kts` includes only `:app`).
- Toolchain (from `gradle/libs.versions.toml` and
  `gradle/wrapper/gradle-wrapper.properties`): Gradle 9.6.1, AGP 9.5.3,
  Kotlin 2.3.21, compileSdk 37.1, targetSdk 36, minSdk 24.
- Firebase project: `national-exam-8ecba`; the app module carries
  `app/google-services.json` (client configuration, committed with the
  module — it is not a private key and must never be replaced with a
  service-account file).
- JDK: the one the CI `setup-java` step installs; no Java toolchain is
  requested by any build script in this repo (see the comment in
  `settings.gradle.kts`).

## ⛔ Standing note: local Gradle builds are blocked in this VM

Do NOT run local Gradle builds in the development VM. The Gradle daemon
starts but the Java client never reaches it over loopback — proven with
isolated loopback tests; Gradle 8.7 and 9.1.0 fail identically. This is
documented in the header of `.github/workflows/build-final.yml` and in
`CLAUDE.md`. The approved path is the cloud build below; verify a change
by pushing and reading the Actions run, never by claiming a local build
succeeded. (The Gradle wrapper files exist, but the workflow itself notes
there is no usable `gradlew` in the Studio export, so CI downloads Gradle
9.6.1 — the version pinned in `gradle/wrapper/gradle-wrapper.properties` —
directly on the runner.)

## Build via CI (the only approved path)

1. Push the branch being delivered (delivery branch at this writing:
   `feature/davidson-course`).
2. Start `.github/workflows/build-final.yml` ("Build Watani Final APK")
   manually via `workflow_dispatch` on that branch (it also runs on
   pushes to the branch list at the top of the workflow file).
3. In that single run, in order: the `build` job restores the signing
   keystore from repository secrets, then runs Layer 1 (gitleaks,
   `:app:lintRelease`, `:app:detekt`), Layer 2
   (`:app:testDebugUnitTest` + `:app:jacocoTestReport` +
   `:app:jacocoCoverageVerification`), Layer 3
   (`:app:testDebugIntegrationUnitTest`), and `gradle assembleRelease`;
   the workflow then verifies the APK is signed with the pinned release
   certificate and refuses to ship otherwise.
4. Emulator jobs in the same workflow (each `needs` the build and runs
   one script from `scripts/` via
   `reactivecircus/android-emulator-runner`): `emulator-reader`,
   `emulator-bidi`, `emulator-dark`, `emulator-theme`, `emulator-girl`,
   `emulator-seasonal`, `emulator-tablet`, `emulator-minsdk`,
   `emulator-clip`, plus the 1.2.71/concepts/announcements proof jobs.
   A red emulator gate blocks delivery of that run's APK.

### Running ONE emulator job

There is no per-job dispatch: emulator jobs are jobs of
`build-final.yml`. To exercise exactly one, dispatch the workflow and
read that job (example: `emulator-reader`, which runs
`sh scripts/run-reader-emulator-test.sh`). The script itself runs, with
up to 3 attempts:

```
gradle :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=sy.medpro.watani.reader.PdfiumReaderOpenTest --console=plain --max-workers=2
```

and captures `logcat-full.txt` plus tombstones afterwards either way.
The other scripts in `scripts/` follow the same shape
(`run-<feature>-emulator-test.sh` → one named instrumentation test class
under `app/src/androidTest/java/sy/medpro/watani/<feature>/`).

## Local test commands (for a machine where Gradle works)

These are the exact Gradle invocations the CI steps use; on the
development VM they are blocked by the note above, so treat CI as the
verdict and these as the reference command lines:

```
gradle :app:testDebugUnitTest :app:testDebugIntegrationUnitTest :app:jacocoTestReport :app:jacocoCoverageVerification --console=plain --max-workers=2
gradle :app:testDebugIntegrationUnitTest --console=plain --max-workers=2   # Layer 3 alone
gradle :app:lintRelease --console=plain --max-workers=2
gradle :app:detekt --console=plain --max-workers=2
gradle assembleRelease --console=plain --max-workers=2
```

Test source sets: `app/src/test` (unit + Layer 3 integration, 135 Kotlin
files at this writing) and `app/src/androidTest` (instrumentation proofs,
14 Kotlin files). Test counts and the JaCoCo floor are governed by
`docs/RELEASE_CHECKLIST.md`, not by this file.

## detekt baseline workflow

`.github/workflows/detekt-baseline.yml` ("Generate detekt baseline",
manual dispatch only) runs `gradle :app:detektBaseline` and uploads
`config/detekt/baseline.xml` as the `detekt-baseline` artifact
(14-day retention). It changes no code by itself.

## Secrets table (names only — no values anywhere in this repo)

| Name | Purpose | Where set | Loss impact |
|---|---|---|---|
| `WATANI_KEYSTORE_BASE64` | Release signing keystore, restored on the CI runner before signing | GitHub repository secret, consumed by `build-final.yml` | No signed release can be produced; the update chain to installed copies breaks |
| `WATANI_KEYSTORE_PASSWORD` | Password for that keystore, passed to the signing steps | GitHub repository secret, consumed by `build-final.yml` | Same as above — signing steps fail |
| `WATANI_KEY_PASSWORD` | Password for the release key inside the keystore | GitHub repository secret, consumed by `build-final.yml` | Same as above — signing steps fail |
| `app/google-services.json` | Firebase client configuration for project `national-exam-8ecba` (not a secret value store) | Committed file at `app/google-services.json` | App cannot initialise Firebase services (auth, messaging, Crashlytics) |
| `debug.keystore` (repo root) | Debug signing referenced by `app/build.gradle.kts` for the debug build type | Committed file at repo root (debug credential by design) | Debug/emulator builds in CI cannot be signed |

No other secrets are read by the app build. In particular there is no
Gemini/API key for this app (see README).
