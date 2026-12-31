#!/bin/sh
# 1.2.115 proof runner: Release12115ProofTest — step-by-step back: ECG session, Damascus fold, grouped tabs.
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
if [ "$code" != "0" ]; then echo "assemble failed"; exit $code; fi
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.proofs12115.Release12115ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-12115.txt 2>&1
cat instrument-12115.txt
if grep -q "^OK (" instrument-12115.txt; then code=0; else code=1; fi
mkdir -p screenshots_12115
for f in 12115_1_strip_center.png 12115_2_strip_session.png 12115_3_ecg_home.png 12115_4_damascus_expanded.png 12115_5_ratecalc_tab.png; do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f screenshots_12115/$f 2>/dev/null || true
  size=$(stat -c%s "screenshots_12115/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > screenshots_12115/$f 2>/dev/null || true
  fi
  size=$(stat -c%s "screenshots_12115/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "screenshots_12115/$f"; fi
done
adb logcat -d -v threadtime > logcat-12115.txt 2>/dev/null || true
ls -la screenshots_12115/
exit $code
