#!/bin/sh
# 1.2.81 proof runner: invoked as ONE line from
# build-final.yml's emulator-1281 job (the emulator runner mangles
# multi-line shell loops in its `script:` input). Runs the
# Release1281ProofTest instrumentation class — Settings eye
# section, quiz top bar without the eye button, the German
# legacy report through the real player flow, and the break
# overlay — then pulls the proof screenshots the test wrote
# into the app's external files dir.
#
# Manual install + `am instrument` drive — NOT connectedDebugAndroidTest:
# AGP's connected task UNINSTALLS the app the moment the tests end,
# so the proof screenshots in the app's external files dir die with
# it and every post-task pull reads a 42-byte "unknown package"
# error text instead of a PNG (run 4 proved it: 4 PNGs written,
# exists=true, 225/37/113/70 KB — artifact uploaded with 0 PNGs).
# Driving the instrumentation by hand keeps the app installed
# while the screenshots are pulled (the DarkPaletteProofTest
# mechanism, scripts/run-dark-emulator-test.sh).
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
# stopping the launcher beforehand removes the ANR source.
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.proofs1281.Release1281ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-1281.txt 2>&1
cat instrument-1281.txt
if grep -q "^OK (" instrument-1281.txt; then
  code=0
else
  code=1
fi
mkdir -p screenshots_1281
# Pull as the adb SHELL (plain adb pull): on these emulator images
# the shell can read the app's external files dir (the discovery
# listing below proves it), while `run-as ... cat <absolute path>`
# is denied by scoped storage and silently yields an error string.
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1281_1_settings_eye.png screenshots_1281/1281_1_settings_eye.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1281_2_quiz_topbar.png screenshots_1281/1281_2_quiz_topbar.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1281_3_german_report.png screenshots_1281/1281_3_german_report.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1281_4_eye_break_overlay.png screenshots_1281/1281_4_eye_break_overlay.png 2>/dev/null || true
# Fallback for any file the pull missed: run-as with the same path.
for f in 1281_1_settings_eye.png 1281_2_quiz_topbar.png 1281_3_german_report.png 1281_4_eye_break_overlay.png; do
  size=$(stat -c%s "screenshots_1281/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > screenshots_1281/$f 2>/dev/null || true
  fi
done
# Never ship an error text as a "screenshot": a real PNG is far
# larger than the 42-byte run-as failure string.
for f in screenshots_1281/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-1281.txt
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-1281.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-1281.txt 2>/dev/null || true
ls -la screenshots_1281/
exit $code
