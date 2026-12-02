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
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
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
# The frame-by-frame cold-start proof now lives INSIDE
# Release1271ProofTest (coldStart_entryOwnsTheFirstFrames):
# shell screenrecord lost its surface on this harness twice
# (lost frames, then a black tail), while the in-test
# UiAutomation screenshots capture the composited screen
# reliably. Its frames land in the app's files dir and are
# pulled with the other screenshots below.
mkdir -p proof1271_screenshots/coldstart
adb shell am force-stop sy.medpro.watani || true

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
for i in 0 1 2 3 4 5 6 7; do
  f="coldstart_frame_$i.png"
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f "proof1271_screenshots/coldstart/$f" 2>/dev/null || true
  size=$(stat -c%s "proof1271_screenshots/coldstart/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then rm -f "proof1271_screenshots/coldstart/$f"; fi
done
ls -la proof1271_screenshots/ proof1271_screenshots/coldstart/
exit $code
