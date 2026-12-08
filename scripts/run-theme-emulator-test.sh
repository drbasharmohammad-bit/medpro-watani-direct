#!/bin/sh
# Dark-palette proof runner (build 1.2.67): invoked as ONE line from
# build-final.yml's emulator-dark job (the emulator runner mangles
# multi-line shell loops in its `script:` input).
#
# Manual install + `am instrument` drive — NOT connectedDebugAndroidTest:
# AGP's connected task UNINSTALLS the app the moment the tests end,
# so the proof screenshots in the app's external files dir die with
# it and every post-task pull reads a 42-byte "unknown package"
# error text instead of a PNG (the bidi artifact carries exactly
# that, silently). Driving the instrumentation by hand keeps the
# app installed while the screenshots are pulled.
set +e
code=1
attempt=1
while [ "$attempt" -le 3 ]; do
  gradle :app:assembleProductionDebug :app:assembleProductionDebugAndroidTest \
    --console=plain --max-workers=2
  code=$?
  if [ "$code" = "0" ]; then break; fi
  echo "assemble attempt $attempt failed (exit $code); retrying in 20s..."
  sleep 20
  attempt=$((attempt + 1))
done
if [ "$code" != "0" ]; then
  echo "assemble failed after retries"
  exit $code
fi
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
# The CI emulator's Pixel Launcher can hang under load and throw
# its ANR dialog over the app mid-test (it covered two proof
# screenshots in run 46714194349). The tests never go HOME, so
# stopping the launcher beforehand removes the ANR source; the
# test's shoot() also sweeps any such dialog away as a backstop.
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.coverage.ThemeCoverageProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-theme.txt 2>&1
cat instrument-theme.txt
if grep -q "^OK (" instrument-theme.txt; then
  code=0
else
  code=1
fi
mkdir -p theme_screenshots
# Pull as the adb SHELL (plain adb pull): on these emulator images
# the shell can read the app's external files dir (the discovery
# listing below proves it), while `run-as ... cat <absolute path>`
# is denied by scoped storage and silently yields an error string.
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_dav_track.png theme_screenshots/dark_dav_track.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_dav_track.png theme_screenshots/girl_dav_track.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_dav_chapter.png theme_screenshots/dark_dav_chapter.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_dav_chapter.png theme_screenshots/girl_dav_chapter.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_tools.png theme_screenshots/dark_tools.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_tools.png theme_screenshots/girl_tools.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_cases.png theme_screenshots/dark_cases.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_cases.png theme_screenshots/girl_cases.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_concepts.png theme_screenshots/dark_concepts.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_concepts.png theme_screenshots/girl_concepts.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_cards.png theme_screenshots/dark_cards.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_cards.png theme_screenshots/girl_cards.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_firstaid.png theme_screenshots/dark_firstaid.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_firstaid.png theme_screenshots/girl_firstaid.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_library.png theme_screenshots/dark_library.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_library.png theme_screenshots/girl_library.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/light_profile_top.png theme_screenshots/light_profile_top.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/light_profile_fields.png theme_screenshots/light_profile_fields.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_profile_top.png theme_screenshots/dark_profile_top.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_profile_fields.png theme_screenshots/dark_profile_fields.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_profile_top.png theme_screenshots/girl_profile_top.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/girl_profile_fields.png theme_screenshots/girl_profile_fields.png 2>/dev/null || true
# Fallback for any file the pull missed: run-as with the same path.
for f in dark_dav_track.png girl_dav_track.png dark_dav_chapter.png girl_dav_chapter.png dark_tools.png girl_tools.png dark_cases.png girl_cases.png dark_concepts.png girl_concepts.png dark_cards.png girl_cards.png dark_firstaid.png girl_firstaid.png dark_library.png girl_library.png light_profile_top.png light_profile_fields.png dark_profile_top.png dark_profile_fields.png girl_profile_top.png girl_profile_fields.png; do
  size=$(stat -c%s "theme_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > theme_screenshots/$f 2>/dev/null || true
  fi
done
# Never ship an error text as a "screenshot": a real PNG is far
# larger than the 42-byte run-as failure string.
for f in theme_screenshots/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-theme.txt
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-theme.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-theme.txt 2>/dev/null || true
exit $code
