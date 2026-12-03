# Med Pro — Watani (Android app)

Native Kotlin + Jetpack Compose app, package `sy.medpro.watani`,
for Syrian medical students (national-exam question banks, library,
clinical cases, First Aid course and more). Content is served from
the content network and downloaded in-app; it is not bundled in
the APK.

## Build

There is NO local Gradle build in the development VM (the Gradle
daemon cannot be reached over loopback there — see CLAUDE.md).
The only build path is GitHub Actions:

- Workflow: `.github/workflows/build-final.yml`, started manually
  (`workflow_dispatch`) on the branch being delivered.
- The workflow runs the three-layer gate (static analysis +
  unit tests + integration/emulator tests) and produces the
  signed delivery APK in the same run.

## Signing — do not touch

The release signing config in `app/build.gradle.kts`
(`signingConfig = signingConfigs.getByName("release")`, and the
debug build's `debugConfig` assignment) is part of the shipped
update chain: every public build is signed with the same
certificate so students can update in place. NEVER remove or
change a signingConfig line, and never build a public APK with a
different key — doing so breaks updates for every installed copy.
The keystore itself is restored in CI from repository secrets;
no keystore or secret value belongs in this repository.

## No .env / no Gemini key

This app does not use a Gemini API key and needs no `.env` file.
(The AI Studio template this README once carried described a
different project shape; the in-app assistant that used such a
key was removed in build 1.2.18.)

Full developer documentation (setup, architecture, secrets table)
is delivered with the Wave 6 documentation pass; this README
carries only the facts a newcomer must not get wrong.
