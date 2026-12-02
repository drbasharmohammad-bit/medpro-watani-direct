#!/bin/sh
# «استكمال الصور» proof runner (build 1.2.72): manual install +
# `am instrument` drive — NOT connectedDebugAndroidTest (AGP's
# connected task uninstalls the app before screenshots can be
# pulled; same discipline as scripts/run-conceptimg-emulator-test.sh).
# Assumes: APKs already assembled, an emulator already booted
# and visible to adb.
# Pulls the two completion-card shots — the running state with
# its live counter + cancel, and the decided partial end state —
# for the supervisor's eye check.
set +e
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.conceptscomplete.ConceptsCompletionProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-conceptscomplete.txt 2>&1
cat instrument-conceptscomplete.txt
if grep -q "^OK (" instrument-conceptscomplete.txt; then
  code=0
else
  code=1
fi
mkdir -p conceptscomplete_screenshots
for f in concepts_completion_progress.png concepts_completion_partial.png; do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani.test/files/$f conceptscomplete_screenshots/$f 2>/dev/null || true
  size=$(stat -c%s "conceptscomplete_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani.test cat /storage/emulated/0/Android/data/sy.medpro.watani.test/files/$f > conceptscomplete_screenshots/$f 2>/dev/null || true
  fi
  size=$(stat -c%s "conceptscomplete_screenshots/$f" 2>/dev/null || echo 0)
  echo "pulled $f ($size bytes)"
done
{
      echo "== ls test files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani.test/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-conceptscomplete.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-conceptscomplete.txt 2>/dev/null || true
exit $code
