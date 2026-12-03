# Med Pro - Watani — instructions for Claude Code

## Project
- Native Kotlin + Jetpack Compose app, package `sy.medpro.watani`,
  Firebase project `national-exam-8ecba`, Google sign-in required.
- Content lives on the content network (`watani-content.pages.dev/v1`),
  never bundled as files in Firestore and never invented in code.

## Build — READ THIS FIRST
- DO NOT run local Gradle builds in this VM. The Gradle daemon starts
  but the Java client never reaches it over loopback (proven with
  isolated loopback tests; Gradle 8.7 and 9.1.0 fail identically).
- The build path is GitHub Actions: `.github/workflows/build-final.yml`,
  started manually (`workflow_dispatch`) on the branch being delivered
  (Gradle 9.3.1 downloaded on the runner; the signing keystore is
  restored from repository secrets — never print or commit their values).
  Verify a change by pushing and reading the Actions run log, never by
  claiming a local build succeeded.

## Hard rules (Dr. Bashar's standing orders)
- NO invented content: no hard-coded links, numbers, questions, points,
  fake names or statistics in code. An honest "no data / not working"
  state is acceptable; a faked one is not.
- Medical images stay in English, in their exact original places.
  Never generate realistic medical images (CT/MRI/fundus/dermatology).
  Generatable precisely: waves, curves, numbers, text (ECG, spirometry,
  CTG, ABG, labs, calculators).
- Auscultation trainer = verified real recordings only, no synthesised
  substitute. Content is distributed over the content network, offline
  after download — never bundled in the APK.
- RTL Arabic throughout. App identity: maroon #7A1F2B, background
  #FBF3F4, gold #D4AF37. Never change the app icon (maroon square,
  white M, gold +).
- Every feature must be wired from EVERY entry point (home dashboard,
  side drawer, progress screen). A screen that exists but has no
  routing case is a bug, not a feature. Verify wiring with grep from
  each entry point before claiming done.
- No partial delivery claims. A task is done only when: code is in
  place, wiring is verified, the Actions build succeeds, and the APK
  is dex-checked. Report failures immediately and plainly.
- Never print, commit, or paste secrets, tokens, or API keys.

## Work order
The Oct/Nov work order that used to stand here is complete and
was removed (D-21, Wave 1): current scope is set per delivery
program by the doctor, not by a standing list in this file.
