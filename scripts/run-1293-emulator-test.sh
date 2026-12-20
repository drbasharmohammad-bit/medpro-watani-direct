#!/bin/sh
# 1.2.93 proof runner: Release1293ProofTest — dawra auto-download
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
  -e class sy.medpro.watani.proofs1293.Release1293ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-1293.txt 2>&1
cat instrument-1293.txt
if grep -q "^OK (" instrument-1293.txt; then
  code=0
else
  code=1
fi
mkdir -p screenshots_1293
# Pull as the adb SHELL (plain adb pull): on these emulator images
# the shell can read the app's external files dir (the discovery
# listing below proves it), while `run-as ... cat <absolute path>`
# is denied by scoped storage and silently yields an error string.
# PULLS1293
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_1_dawra_auto_download_progress.png screenshots_1293/1293_1_dawra_auto_download_progress.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_2_dawra_auto_download_retry.png screenshots_1293/1293_2_dawra_auto_download_retry.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_3_dawra_pull_refresh.png screenshots_1293/1293_3_dawra_pull_refresh.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_4_self_test_on_hidden.png screenshots_1293/1293_4_self_test_on_hidden.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_5_self_test_off_revealed.png screenshots_1293/1293_5_self_test_off_revealed.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_6_simulator_choices.png screenshots_1293/1293_6_simulator_choices.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_7_simulator_normal_question_card.png screenshots_1293/1293_7_simulator_normal_question_card.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_8_self_test_ordinary_screen.png screenshots_1293/1293_8_self_test_ordinary_screen.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_9_audio_cases_no_flicker.png screenshots_1293/1293_9_audio_cases_no_flicker.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_10_personal_files.png screenshots_1293/1293_10_personal_files.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_11a_dashboard_reading_first.png screenshots_1293/1293_11a_dashboard_reading_first.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_11_dashboard_dotted_pens.png screenshots_1293/1293_11_dashboard_dotted_pens.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_12_dashboard_draw_hand_pan.png screenshots_1293/1293_12_dashboard_draw_hand_pan.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_13_dashboard_page2_save.png screenshots_1293/1293_13_dashboard_page2_save.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_14_dashboard_lasso_paper_ball.png screenshots_1293/1293_14_dashboard_lasso_paper_ball.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_15_important_beside_universities.png screenshots_1293/1293_15_important_beside_universities.png 2>/dev/null || true
adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/1293_16_wizari_models.png screenshots_1293/1293_16_wizari_models.png 2>/dev/null || true
# Fallback
for f in 1293_1_dawra_auto_download_progress.png 1293_2_dawra_auto_download_retry.png 1293_3_dawra_pull_refresh.png 1293_4_self_test_on_hidden.png 1293_5_self_test_off_revealed.png 1293_6_simulator_choices.png 1293_7_simulator_normal_question_card.png 1293_8_self_test_ordinary_screen.png 1293_9_audio_cases_no_flicker.png 1293_10_personal_files.png 1293_11_dashboard_dotted_pens.png 1293_12_dashboard_draw_hand_pan.png 1293_13_dashboard_page2_save.png 1293_14_dashboard_lasso_paper_ball.png 1293_15_important_beside_universities.png 1293_16_wizari_models.png; do
  size=$(stat -c%s "screenshots_1293/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > screenshots_1293/$f 2>/dev/null || true
  fi
done
# Never ship an error text as a "screenshot": a real PNG is far
# larger than the 42-byte run-as failure string.
for f in screenshots_1293/*.png; do
  size=$(stat -c%s "$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "$f"; fi
done
{
      echo "== instrument result =="
      cat instrument-1293.txt
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-1293.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-1293.txt 2>/dev/null || true
ls -la screenshots_1293/
exit $code
