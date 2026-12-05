# Med Pro — Watani (Android app)

Native Kotlin + Jetpack Compose app, package `sy.medpro.watani`, for Syrian
medical students: national-exam (Watani) question banks, university dawrat
banks, a downloadable library, clinical cases and a virtual patient, the
First Aid interactive course, a Davidson course, calculators and study
tools. Content is served from the content network
(`watani-content.pages.dev/v1`, gateway-restricted parts via the
`watani-api` Worker) and downloaded in-app; it is not bundled in the APK.
Sign-in is Google sign-in; paid sections unlock with a single activation
code redeemed against the gateway.

## Repository truth (one place)

- Canonical app repo: this repository. Delivery branch at the Wave 6
  documentation pass: `feature/davidson-course` (HEAD `9d6a6b9` when this
  file was written — always re-check with `git log -1`).
- The older `~/workspace/apk-1.2-build/repo` tree is frozen at build 1.2.8
  and is NOT a build source.
- Build workflow: `.github/workflows/build-final.yml` (name: "Build Watani
  Final APK"), triggered manually (`workflow_dispatch`) and on pushes to
  the branch list declared at the top of that file (which includes
  `feature/davidson-course`). A second workflow,
  `.github/workflows/detekt-baseline.yml`, only regenerates the detekt
  baseline on manual dispatch.
- Current version in `app/build.gradle.kts`: versionName `1.2.72`,
  versionCode `74346`, minSdk 24, targetSdk 36, compileSdk 37.1.

## Build / test / release

- There is NO local Gradle build in the development VM (see
  `docs/SETUP.md` for the documented evidence). The only approved build
  path is GitHub Actions via `build-final.yml`.
- The workflow runs the three-layer gate in the same run that produces
  the signed APK: Layer 1 static analysis (gitleaks, Android Lint,
  detekt), Layer 2 unit tests (`:app:testDebugUnitTest` + JaCoCo floor),
  Layer 3 integration tests (`:app:testDebugIntegrationUnitTest`), plus
  per-feature emulator jobs (reader, bidi, dark, theme, girl, seasonal,
  tablet, minsdk, clip, and more — each driven by a script in `scripts/`).
- Release rules live in `docs/RELEASE_CHECKLIST.md`; per-release records
  use `docs/RELEASE_RECORD_TEMPLATE.md`.

## Signing — do not touch

The release signing config in `app/build.gradle.kts`
(`signingConfig = signingConfigs.getByName("release")`, and the debug
build's `debugConfig` assignment) is part of the shipped update chain:
every public build is signed with the same certificate so students can
update in place. NEVER remove or change a signingConfig line, and never
build a public APK with a different key. The keystore is restored in CI
from GitHub repository secrets (names in `docs/SETUP.md`); no keystore or
secret value belongs in this repository.

## No .env / no Gemini key

This app does not use a Gemini API key and needs no `.env` file. (The AI
Studio template an earlier README carried described a different project
shape; the in-app assistant that used such a key was removed in build
1.2.18. The `.env.example` file in the root is that template leftover.)

## Documentation map

- `docs/SETUP.md` — environment, CI build, one emulator job, local test
  commands, secrets table.
- `docs/ARCHITECTURE.md` — layers, packages, reader, content loading,
  toolchain versions.
- `docs/RELEASE_CHECKLIST.md` — the mandatory three-layer release gate.
- `CLAUDE.md` — standing working rules for this repo.
