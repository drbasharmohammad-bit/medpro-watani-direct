#!/bin/sh
# Concept clinical image proof runner (build 1.2.70, IMG):
# manual install + `am instrument` drive — NOT
# connectedDebugAndroidTest (AGP's connected task uninstalls
# the app before screenshots can be pulled; same discipline as
# scripts/run-announcements-emulator-test.sh).
# Assumes: APKs already assembled, an emulator already booted
# and visible to adb.
# Pulls concept_image_proof.png — the concept card whose image
# renders from the local concept_images cache — for the
# supervisor's eye check.
set +e
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.conceptimg.ConceptImageProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-conceptimg.txt 2>&1
cat instrument-conceptimg.txt
if grep -q "^OK (" instrument-conceptimg.txt; then
  code=0
else
  code=1
fi
mkdir -p conceptimg_screenshots
for f in concept_image_proof.png; do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani.test/files/$f conceptimg_screenshots/$f 2>/dev/null || true
  size=$(stat -c%s "conceptimg_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani.test cat /storage/emulated/0/Android/data/sy.medpro.watani.test/files/$f > conceptimg_screenshots/$f 2>/dev/null || true
  fi
  size=$(stat -c%s "conceptimg_screenshots/$f" 2>/dev/null || echo 0)
  echo "pulled $f ($size bytes)"
done
{
      echo "== ls test files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani.test/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-conceptimg.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-conceptimg.txt 2>/dev/null || true
exit $code
