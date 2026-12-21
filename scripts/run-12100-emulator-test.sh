#!/bin/sh
# 1.2.96 proof runner: Release12100ProofTest — reader fullscreen
# page turning (buttons + swipe), real rotation, real PDF.
# Manual am-instrument mechanism.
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
  -e class sy.medpro.watani.proofs12100.Release12100ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-12100.txt 2>&1
cat instrument-12100.txt
if grep -q "^OK (" instrument-12100.txt; then
  code=0
else
  code=1
fi
mkdir -p screenshots_12100
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/12100_1_question_portrait.png screenshots_12100/12100_1_question_portrait.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/12100_2_celebration_mid.png screenshots_12100/12100_2_celebration_mid.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/12100_3_celebration_late.png screenshots_12100/12100_3_celebration_late.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/12100_4_question_landscape.png screenshots_12100/12100_4_question_landscape.png 2>/dev/null || true
# Pull as the adb SHELL (plain adb pull): on these emulator images
# the shell can read the app's external files dir (the discovery
# listing below proves it), while `run-as ... cat <absolute path>`
# is denied by scoped storage and silently yields an error string.
# PULLS12100
# Fallback
for f in 12100_1_question_portrait.png 12100_2_celebration_mid.png 12100_3_celebration_late.png 12100_4_question_landscape.png; do
  size=$(stat -c%s "screenshots_12100/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > screenshots_12100/$f 2>/dev/null || true
  fi
done
# Never ship an error text as a "screenshot": a real PNG is far
# larger than the 42-byte run-as failure string.
for f in screenshots_12100/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-12100.txt
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-12100.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-12100.txt 2>/dev/null || true
ls -la screenshots_12100/
exit $code
