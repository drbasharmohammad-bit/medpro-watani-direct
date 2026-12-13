#!/bin/sh
# Audio-cases proof runner (200 English + German narration):
# same manual install + instrument drive as the tablet runner.
# Renders list/player/investigations/question/result + a German
# case with narration from seeded local content, screenshots
# pulled as artifacts.
# Phone window (pixel_6 profile, no resize).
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
adb shell am instrument -w \
  -e class sy.medpro.watani.audiocases.AudioCasesProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-audio.txt 2>&1
cat instrument-audio.txt
if grep -q "^OK (" instrument-audio.txt; then
  code=0
else
  code=1
fi
mkdir -p audio_screenshots
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/audio_list.png audio_screenshots/audio_list.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/audio_case_player.png audio_screenshots/audio_case_player.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/audio_investigations.png audio_screenshots/audio_investigations.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/audio_question.png audio_screenshots/audio_question.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/audio_result.png audio_screenshots/audio_result.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/german_case_audio.png audio_screenshots/german_case_audio.png 2>/dev/null || true
for f in audio_list.png audio_case_player.png audio_investigations.png audio_question.png audio_result.png german_case_audio.png; do
  size=$(stat -c%s "audio_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > audio_screenshots/$f 2>/dev/null || true
  fi
done
for f in audio_screenshots/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-audio.txt
      echo "== wm size =="
      adb shell wm size 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
    } > discovery-audio.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-audio.txt 2>/dev/null || true
exit $code
