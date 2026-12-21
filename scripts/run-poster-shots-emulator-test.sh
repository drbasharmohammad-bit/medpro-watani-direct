#!/bin/sh
# Poster screenshots runner: install both APKs, run only
# PosterShotsTest, pull every poster_*.png + manifest.
set +e
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.posters.PosterShotsTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-poster.txt 2>&1
cat instrument-poster.txt
if grep -q "^OK (" instrument-poster.txt; then code=0; else code=1; fi
mkdir -p poster_screenshots
for f in $(adb shell ls /storage/emulated/0/Android/data/sy.medpro.watani/files/ 2>/dev/null | tr -d "\r" | grep -E "^poster[_-].*\.(png|txt)$"); do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f poster_screenshots/$f 2>/dev/null || true
done
ls -la poster_screenshots/
echo "poster png count: $(ls poster_screenshots/poster_*.png 2>/dev/null | wc -l)"
adb logcat -d -v threadtime > logcat-poster.txt 2>/dev/null || true
adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
sleep 2
pkill -9 -f 'qemu-system' >/dev/null 2>&1 || true
pkill -9 -f 'netsimd' >/dev/null 2>&1 || true
exit $code
