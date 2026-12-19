#!/bin/sh
# 1.2.87 proof runner: invoked as ONE line from
# build-final.yml's emulator-1290 job. Runs Release1290ProofTest
# — the classic crossword grid dominating the screen with the
# numbered أفقي/عمودي clue lists under it (real pack board),
# the drawer's four standalone items outside any group, and
# «بطاقاتي» grouped by subject — then pulls the proof
# screenshots while the app is still installed (the 1.2.81
# manual am-instrument mechanism; connectedAndroidTest would
# uninstall first and delete them).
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
  -e class sy.medpro.watani.proofs1290.Release1290ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-1290.txt 2>&1
cat instrument-1290.txt
if grep -q "^OK (" instrument-1290.txt; then
  code=0
else
  code=1
fi
mkdir -p screenshots_1290
# Pull as the adb SHELL (plain adb pull): on these emulator images
# the shell can read the app's external files dir (the discovery
# listing below proves it), while `run-as ... cat <absolute path>`
# is denied by scoped storage and silently yields an error string.
# PULLS1290
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1290_1_edit_real_page.png screenshots_1290/1290_1_edit_real_page.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1290_2_ink_one_finger.png screenshots_1290/1290_2_ink_one_finger.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1290_3_pinch_zoom_pan.png screenshots_1290/1290_3_pinch_zoom_pan.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1290_4_back_to_read.png screenshots_1290/1290_4_back_to_read.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1290_5_reenter_ink_kept.png screenshots_1290/1290_5_reenter_ink_kept.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1290_6_edit_next_page.png screenshots_1290/1290_6_edit_next_page.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1290_7_external_pdf_open.png screenshots_1290/1290_7_external_pdf_open.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1290_8_fsrs_keyboard.png screenshots_1290/1290_8_fsrs_keyboard.png 2>/dev/null || true
# Fallback for any file the pull missed: run-as with the same path.
for f in 1290_1_edit_real_page.png 1290_2_ink_one_finger.png 1290_3_pinch_zoom_pan.png 1290_4_back_to_read.png 1290_5_reenter_ink_kept.png 1290_6_edit_next_page.png 1290_7_external_pdf_open.png 1290_8_fsrs_keyboard.png; do
  size=$(stat -c%s "screenshots_1290/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > screenshots_1290/$f 2>/dev/null || true
  fi
done
# Never ship an error text as a "screenshot": a real PNG is far
# larger than the 42-byte run-as failure string.
for f in screenshots_1290/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-1290.txt
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-1290.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-1290.txt 2>/dev/null || true
ls -la screenshots_1290/
exit $code
