#!/bin/sh
# Tablet-layout proof runner (build 1.2.68): same manual
# install + instrument drive as the theme runner (AGP's connected
# task would uninstall the app and take the screenshots with it).
# Before instrumenting, the emulator display is resized to a
# tablet window: 1600x2560 px at density 320 = 800 dp wide
# (smallest-width >= 600 dp), so the app's WidthBreakpoints
# tablet pattern is what the screenshots actually exercise.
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
adb shell am force-stop com.google.android.apps.nexuslauncher || true
# Tablet window: 800 dp wide at density 320 (sw800 >= 600 dp).
adb shell wm size 1600x2560
adb shell wm density 320
adb shell wm size
adb shell am instrument -w \
  -e class sy.medpro.watani.coverage.TabletLayoutProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-tablet.txt 2>&1
cat instrument-tablet.txt
if grep -q "^OK (" instrument-tablet.txt; then
  code=0
else
  code=1
fi
mkdir -p tablet_screenshots
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/tablet_dark_tools.png tablet_screenshots/tablet_dark_tools.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/tablet_girl_tools.png tablet_screenshots/tablet_girl_tools.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/tablet_girl_concepts.png tablet_screenshots/tablet_girl_concepts.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/tablet_light_tools.png tablet_screenshots/tablet_light_tools.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/tablet_light_concepts.png tablet_screenshots/tablet_light_concepts.png 2>/dev/null || true
for f in tablet_dark_tools.png tablet_girl_tools.png tablet_girl_concepts.png tablet_light_tools.png tablet_light_concepts.png; do
  size=$(stat -c%s "tablet_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > tablet_screenshots/$f 2>/dev/null || true
  fi
done
for f in tablet_screenshots/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-tablet.txt
      echo "== wm size =="
      adb shell wm size 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
    } > discovery-tablet.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-tablet.txt 2>/dev/null || true
exit $code
