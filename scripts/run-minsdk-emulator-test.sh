#!/bin/sh
# minSdk smoke runner (build 1.2.68): invoked as ONE line from
# build-final.yml's emulator-minsdk job, which boots an API 24
# (Android 7.0 = minSdk) emulator. Manual install + `am instrument`
# drive, same pattern as the dark/theme runners. No screenshots:
# UiAutomation.takeScreenshot does not exist on API 24 — the test
# class asserts composition and the real MainActivity reaching
# RESUMED instead of taking pictures.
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
  -e class sy.medpro.watani.minsdk.MinSdkSmokeTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-minsdk.txt 2>&1
cat instrument-minsdk.txt
if grep -q "^OK (" instrument-minsdk.txt; then
  code=0
else
  code=1
fi
{
      echo "== instrument result =="
      cat instrument-minsdk.txt
      echo "== device api =="
      adb shell getprop ro.build.version.sdk
      adb shell getprop ro.build.version.release
    } > discovery-minsdk.txt 2>&1 || true
adb logcat -d -v threadtime > logcat-minsdk.txt 2>/dev/null || true
exit $code
