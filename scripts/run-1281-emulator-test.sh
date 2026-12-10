# 1.2.81 proof runner: invoked as ONE line from
# build-final.yml's emulator-1281 job (the emulator runner mangles
# multi-line shell loops in its `script:` input). Runs the
# Release1281ProofTest instrumentation class — Settings eye
# section, quiz top bar without the eye button, the German
# legacy report through the real player flow, and the break
# overlay — then pulls the proof screenshots the test wrote
# into the app's external files dir.
# Retry discipline mirrors the bidi runner: transient Gradle
# resolution flakes must not masquerade as a display verdict.
set +e
code=1
attempt=1
while [ "$attempt" -le 3 ]; do
  gradle :app:connectedProductionDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.additionalTestOutputDir=/storage/emulated/0/Android/data/sy.medpro.watani.test/files \
    -Pandroid.testInstrumentationRunnerArguments.class=sy.medpro.watani.proofs1281.Release1281ProofTest \
    --console=plain --max-workers=2
  code=$?
  if [ "$code" = "0" ]; then break; fi
  echo "connectedProductionDebugAndroidTest attempt $attempt failed (exit $code); retrying in 20s..."
  sleep 20
  attempt=$((attempt + 1))
done
mkdir -p screenshots_1281
for f in 1281_1_settings_eye.png 1281_2_quiz_topbar.png 1281_3_german_report.png 1281_4_eye_break_overlay.png; do
  adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > screenshots_1281/$f 2>/dev/null || true
  size=$(stat -c%s "screenshots_1281/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb pull /storage/emulated/0/Android/data/sy.medpro.watani.test/files/$f screenshots_1281/$f 2>/dev/null || true
  fi
  size=$(stat -c%s "screenshots_1281/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "screenshots_1281/$f"; fi
done
# The connected task uninstalls the app before the run-as pull
# above can run («run-as: unknown package» in run 2 — the same
# for every proof job that run). Screenshots also land in
# androidTest-results via additionalTestOutputDir: recover them
# from there as well.
for f in $(find app/build/outputs/androidTest-results -name '1281_*.png' 2>/dev/null); do
  cp "$f" "screenshots_1281/$(basename "$f")" 2>/dev/null || true
done
{
      echo "== ls Android/data =="
      adb shell ls /sdcard/Android/data/ 2>&1
      echo "== ls test files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani.test/files/ 2>&1
      echo "== ls target files dir =="
      adb shell ls -la /sdcard/Android/data/sy.medpro.watani/files/ 2>&1
      echo "== ProofShoot logcat lines =="
      adb logcat -d -s ProofShoot 2>&1
    } > discovery-1281.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-1281.txt 2>/dev/null || true
ls -la screenshots_1281/
exit $code
