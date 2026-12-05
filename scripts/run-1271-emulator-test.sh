#!/bin/sh
# Build 1.2.71 proof runner (items C + D): manual install + `am
# instrument` drive — NOT connectedDebugAndroidTest (AGP's
# connected task uninstalls the app before screenshots can be
# pulled; same discipline as scripts/run-seasonal-emulator-test.sh).
# Assumes: APKs already assembled, an emulator already booted and
# visible to adb.
#
# Sequence:
#  1. Release1271ProofTest — entry frame sequence, «شو الجديد»,
#     launcher icon on/off (leaves a seeded ACTIVE seasonal pack
#     in the app's real prefs + cache, duration 600s).
#  2. AnnouncementCenterProofTest — item D-5.
#  3. TRUE cold start of the real app against that seeded pack:
#     force-stop, start MainActivity, and screencap FRAME BY
#     FRAME from before the launch (the item-C binding proof:
#     the entry must own the screen from the first app frame —
#     no maroon interface flipping into it).
set +e
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true

adb shell am instrument -w \
  -e class sy.medpro.watani.proofs1271.Release1271ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-1271.txt 2>&1
cat instrument-1271.txt
if grep -q "^OK (" instrument-1271.txt; then code=0; else code=1; fi

adb shell am instrument -w \
  -e class sy.medpro.watani.announce.AnnouncementCenterProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-announce.txt 2>&1
cat instrument-announce.txt
if grep -q "^OK (" instrument-announce.txt; then :; else code=1; fi

# --- Item C: dense cold-start frame capture ---------------------
# Two independent captures of the same cold start: a screenrecord
# (dense frames, extracted later) and a shell-screencap sequence
# (the exec-out variant produced empty files under load in the
# first attempt — shell screencap to /sdcard is the reliable one,
# the same method as scripts/run-seasonal-emulator-test.sh).
# An in-test variant (force-stop + relaunch from inside
# Release1271ProofTest) was tried and removed: force-stopping
# the target package kills the instrumentation run itself
# («Process crashed», run 46859175140). The capture therefore
# lives here, after all instrument runs are done. Each still is
# retried until it lands as a real file (>10KB on-device) — the
# bare one-shot screencap raced the display in earlier attempts.
mkdir -p proof1271_screenshots/coldstart
adb shell am force-stop sy.medpro.watani || true
sleep 1
adb shell screenrecord --time-limit 25 /sdcard/coldstart.mp4 &
sleep 1
adb shell monkey -p sy.medpro.watani -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
for i in 01 02 03 04 05 06 07 08 09 10 11 12; do
  for try in 1 2 3; do
    adb shell screencap -p /sdcard/cs_$i.png >/dev/null 2>&1 || true
    sz=$(adb shell stat -c%s /sdcard/cs_$i.png 2>/dev/null | tr -d '\r' || echo 0)
    if [ "${sz:-0}" -gt 10000 ] 2>/dev/null; then break; fi
    sleep 0.3
  done
  sleep 0.5
done
adb shell am force-stop sy.medpro.watani || true
sleep 3
adb pull /sdcard/coldstart.mp4 proof1271_screenshots/coldstart/coldstart.mp4 2>/dev/null || true
for i in 01 02 03 04 05 06 07 08 09 10 11 12; do
  adb pull /sdcard/cs_$i.png "proof1271_screenshots/coldstart/cs_$i.png" 2>/dev/null || true
  size=$(stat -c%s "proof1271_screenshots/coldstart/cs_$i.png" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "proof1271_screenshots/coldstart/cs_$i.png"; fi
done

# --- Pull the in-app screenshots ---------------------------------
for f in entry_frame_early.png entry_frame_mid.png entry_frame_settled.png \
         whats_new.png launcher_seasonal.png launcher_default.png \
         launcher_hero_winter.png launcher_hero_default.png \
         announcements_center.png; do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f proof1271_screenshots/$f 2>/dev/null || true
  size=$(stat -c%s "proof1271_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > proof1271_screenshots/$f 2>/dev/null || true
  fi
  size=$(stat -c%s "proof1271_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "proof1271_screenshots/$f"; fi
done
ls -la proof1271_screenshots/ proof1271_screenshots/coldstart/
exit $code
