#!/bin/sh
# Seasonal entry proof runner (Liberation Day fix round, Dec 2026):
# manual install + `am instrument` drive — NOT connectedDebugAndroidTest
# (AGP's connected task uninstalls the app before screenshots can be
# pulled; same discipline as scripts/run-girl-emulator-test.sh).
# Assumes: APKs already assembled, an emulator already booted and
# visible to adb.
set +e
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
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
mkdir -p seasonal_screenshots
for f in seasonal_0_v1_broken.png seasonal_main.png seasonal_main_mid.png seasonal_day5.png seasonal_day6.png seasonal_day7.png seasonal_main_tall.png; do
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
