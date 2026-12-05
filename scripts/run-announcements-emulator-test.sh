#!/bin/sh
# Announcement centre proof runner (build 1.2.70, package A2):
# manual install + `am instrument` drive — NOT
# connectedDebugAndroidTest (AGP's connected task uninstalls
# the app before screenshots can be pulled; same discipline as
# scripts/run-seasonal-emulator-test.sh).
# Assumes: APKs already assembled, an emulator already booted
# and visible to adb.
set +e
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.announce.AnnouncementCenterProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-announcements.txt 2>&1
cat instrument-announcements.txt
if grep -q "^OK (" instrument-announcements.txt; then
  code=0
else
  code=1
fi
mkdir -p announcements_screenshots
for f in announcements_center.png; do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f announcements_screenshots/$f 2>/dev/null || true
  size=$(stat -c%s "announcements_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > announcements_screenshots/$f 2>/dev/null || true
  fi
  size=$(stat -c%s "announcements_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "announcements_screenshots/$f"; fi
done
ls -la announcements_screenshots/
exit $code
