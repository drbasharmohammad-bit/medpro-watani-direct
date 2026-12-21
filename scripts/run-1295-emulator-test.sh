#!/bin/sh
# 1.2.93 proof runner: Release1295ProofTest — dawra auto-download
# progress + retry, pull-to-refresh, self-test switch, simulator
# subject/type/time choices. Manual am-instrument mechanism.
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
  -e class sy.medpro.watani.proofs1295.Release1295ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-1295.txt 2>&1
cat instrument-1295.txt
if grep -q "^OK (" instrument-1295.txt; then
  code=0
else
  code=1
fi
mkdir -p screenshots_1295
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1295_1_reader_reading_topbar.png screenshots_1295/1295_1_reader_reading_topbar.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1295_2_reader_reading_pinch.png screenshots_1295/1295_2_reader_reading_pinch.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1295_3_reader_reading_fullscreen.png screenshots_1295/1295_3_reader_reading_fullscreen.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1295_4_reader_editing.png screenshots_1295/1295_4_reader_editing.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1295_5_reader_editing_fullscreen.png screenshots_1295/1295_5_reader_editing_fullscreen.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1295_6_reader_landscape.png screenshots_1295/1295_6_reader_landscape.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1295_7_reader_landscape_fullscreen.png screenshots_1295/1295_7_reader_landscape_fullscreen.png 2>/dev/null || true
# Pull as the adb SHELL (plain adb pull): on these emulator images
# the shell can read the app's external files dir (the discovery
# listing below proves it), while `run-as ... cat <absolute path>`
# is denied by scoped storage and silently yields an error string.
# PULLS1295
# Fallback
for f in 1295_1_reader_reading_topbar.png 1295_2_reader_reading_pinch.png 1295_3_reader_reading_fullscreen.png 1295_4_reader_editing.png 1295_5_reader_editing_fullscreen.png 1295_6_reader_landscape.png 1295_7_reader_landscape_fullscreen.png; do
  size=$(stat -c%s "screenshots_1295/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > screenshots_1295/$f 2>/dev/null || true
  fi
done
# Never ship an error text as a "screenshot": a real PNG is far
# larger than the 42-byte run-as failure string.
for f in screenshots_1295/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-1295.txt
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-1295.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-1295.txt 2>/dev/null || true
ls -la screenshots_1295/
exit $code
