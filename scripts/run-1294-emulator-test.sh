#!/bin/sh
# 1.2.93 proof runner: Release1294ProofTest — dawra auto-download
# progress + retry, pull-to-refresh, self-test switch, simulator
# subject/type/time choices. Manual am-instrument mechanism.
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
  -e class sy.medpro.watani.proofs1294.Release1294ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-1294.txt 2>&1
cat instrument-1294.txt
if grep -q "^OK (" instrument-1294.txt; then
  code=0
else
  code=1
fi
mkdir -p screenshots_1294
# Pull as the adb SHELL (plain adb pull): on these emulator images
# the shell can read the app's external files dir (the discovery
# listing below proves it), while `run-as ... cat <absolute path>`
# is denied by scoped storage and silently yields an error string.
# PULLS1294
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_1_supportive_ready.png screenshots_1294/1294_1_supportive_ready.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_2_supportive_session.png screenshots_1294/1294_2_supportive_session.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_3_report.png screenshots_1294/1294_3_report.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_4_report_explanation.png screenshots_1294/1294_4_report_explanation.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_5_wizari_section.png screenshots_1294/1294_5_wizari_section.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_6_wizari_subjects.png screenshots_1294/1294_6_wizari_subjects.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_7_concepts_yellow_badge.png screenshots_1294/1294_7_concepts_yellow_badge.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_8_audio_english.png screenshots_1294/1294_8_audio_english.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_9_audio_german.png screenshots_1294/1294_9_audio_german.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_10_reader_reading_first.png screenshots_1294/1294_10_reader_reading_first.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_11_reader_reading_pinch.png screenshots_1294/1294_11_reader_reading_pinch.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_12_reader_text_select.png screenshots_1294/1294_12_reader_text_select.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_13_reader_edit_draw_pinch.png screenshots_1294/1294_13_reader_edit_draw_pinch.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1294_14_reader_reopened.png screenshots_1294/1294_14_reader_reopened.png 2>/dev/null || true
# Fallback
for f in 1294_1_supportive_ready.png 1294_2_supportive_session.png 1294_3_report.png 1294_4_report_explanation.png 1294_5_wizari_section.png 1294_6_wizari_subjects.png 1294_7_concepts_yellow_badge.png 1294_8_audio_english.png 1294_9_audio_german.png 1294_10_reader_reading_first.png 1294_11_reader_reading_pinch.png 1294_12_reader_text_select.png 1294_13_reader_edit_draw_pinch.png 1294_14_reader_reopened.png; do
  size=$(stat -c%s "screenshots_1294/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > screenshots_1294/$f 2>/dev/null || true
  fi
done
# Never ship an error text as a "screenshot": a real PNG is far
# larger than the 42-byte run-as failure string.
for f in screenshots_1294/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-1294.txt
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-1294.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-1294.txt 2>/dev/null || true
ls -la screenshots_1294/
exit $code
