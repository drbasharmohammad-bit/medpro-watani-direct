#!/bin/sh
# Seasonal entry proof runner (Liberation Day fix round, Dec 2026):
# manual install + `am instrument` drive — NOT connectedDebugAndroidTest
# (AGP's connected task uninstalls the app before screenshots can be
# pulled; same discipline as scripts/run-girl-emulator-test.sh).
# Assumes: APKs already assembled, an emulator already booted and
# visible to adb.
set +e
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.seasonal.SeasonalEntryProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-seasonal.txt 2>&1
cat instrument-seasonal.txt
if grep -q "^OK (" instrument-seasonal.txt; then
  code=0
else
  code=1
fi
# 1.2.70 S-BAR cold-start sequence: the instrument run above
# leaves a seeded seasonal pack in the app's prefs + cache
# (SeasonalEntryProofTest.seedEntry). Now boot the REAL app
# cold — force-stop, then launch MainActivity — and screencap
# the launch/splash phase itself (~0.4s: the starting window /
# first frames, where MainActivity's pre-first-frame cream bar
# must already hold), ~1.2s (entry playing), and a settled
# frame (~5s). These cover the phase no compose test can: the
# system starting window through the first composed frame.
adb shell am force-stop sy.medpro.watani || true
sleep 1
adb shell am start -n sy.medpro.watani/.MainActivity >/dev/null 2>&1 \
  || adb shell monkey -p sy.medpro.watani -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
sleep 0.4
adb shell screencap -p /sdcard/sbar_cold_early.png || true
sleep 0.8
adb shell screencap -p /sdcard/sbar_cold_mid.png || true
sleep 4
adb shell screencap -p /sdcard/sbar_cold_settled.png || true
mkdir -p seasonal_screenshots
for f in sbar_cold_early.png sbar_cold_mid.png sbar_cold_settled.png; do
  adb pull /sdcard/$f seasonal_screenshots/$f 2>/dev/null || true
  size=$(stat -c%s "seasonal_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "seasonal_screenshots/$f"; fi
done
for f in seasonal_0_v1_broken.png seasonal_main.png seasonal_main_mid.png seasonal_day5.png seasonal_day6.png seasonal_day7.png seasonal_main_tall.png seasonal_theme_recompose.png; do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f seasonal_screenshots/$f 2>/dev/null || true
  size=$(stat -c%s "seasonal_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > seasonal_screenshots/$f 2>/dev/null || true
  fi
  size=$(stat -c%s "seasonal_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "seasonal_screenshots/$f"; fi
done
ls -la seasonal_screenshots/
exit $code
