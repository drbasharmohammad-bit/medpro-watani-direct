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
  -e class sy.medpro.watani.dark.DarkPaletteProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-dark.txt 2>&1
cat instrument-dark.txt
if grep -q "^OK (" instrument-dark.txt; then
  code=0
else
  code=1
fi
mkdir -p dark_screenshots
# Pull as the adb SHELL (plain adb pull): on these emulator images
# the shell can read the app's external files dir (the discovery
# listing below proves it), while `run-as ... cat <absolute path>`
# is denied by scoped storage and silently yields an error string.
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_1_home.png dark_screenshots/dark_1_home.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_2_bank.png dark_screenshots/dark_2_bank.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/dark_3_quiz.png dark_screenshots/dark_3_quiz.png 2>/dev/null || true
# Fallback for any file the pull missed: run-as with the same path.
for f in dark_1_home.png dark_2_bank.png dark_3_quiz.png; do
  size=$(stat -c%s "dark_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > dark_screenshots/$f 2>/dev/null || true
  fi
done
# Never ship an error text as a "screenshot": a real PNG is far
# larger than the 42-byte run-as failure string.
for f in dark_screenshots/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-dark.txt
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-dark.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-dark.txt 2>/dev/null || true
exit $code
