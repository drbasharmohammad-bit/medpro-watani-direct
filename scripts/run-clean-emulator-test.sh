#!/bin/sh
# Clean-build proof runner (owner order 2026-12-14): home,
# drawer Tools group, quiz question and focus history with no
# character anywhere. Manual install + `am instrument` drive —
# NOT connectedDebugAndroidTest (AGP's connected task uninstalls
# the app before screenshots can be pulled; same discipline as
# scripts/run-dark-emulator-test.sh).
# Assumes: APKs already assembled, an emulator already booted and
# visible to adb.
set +e
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.cleanproof.CleanProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-clean.txt 2>&1
cat instrument-clean.txt
if grep -q "^OK (" instrument-clean.txt; then
  code=0
else
  code=1
fi
mkdir -p clean_screenshots
for f in $(adb shell ls /storage/emulated/0/Android/data/sy.medpro.watani/files/ 2>/dev/null | tr -d "\r" | grep "^clean_.*\.png$"); do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f clean_screenshots/$f 2>/dev/null || true
  size=$(stat -c%s "clean_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > clean_screenshots/$f 2>/dev/null || true
  fi
  size=$(stat -c%s "clean_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "clean_screenshots/$f"; fi
done
ls -la clean_screenshots/
# Wave-5 (run 47103375266): the proof passed and screenshots were pulled,
# but qemu survived the runner action's own `adb emu kill` and the step
# hung on the live process until the job timeout cancelled it. Force the
# emulator processes down here, before returning, so the action's wait
# for process exit completes.
adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
sleep 2
pkill -9 -f 'qemu-system' >/dev/null 2>&1 || true
pkill -9 -f 'netsimd' >/dev/null 2>&1 || true
pkill -9 -f 'crashpad_handler' >/dev/null 2>&1 || true
exit $code
