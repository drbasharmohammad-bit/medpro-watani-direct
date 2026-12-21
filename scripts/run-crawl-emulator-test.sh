#!/bin/sh
# Full-surface crawl runner (owner order 2026-12-21): every
# tab, drawer title and tools tile composed through the real
# navigation hosts, one screenshot each. Unlike the older
# proof scripts this one FAILS if screenshots are missing:
# the pulled PNG count must equal the manifest line count,
# so an empty artifact can never pass green again.
# Assumes: APKs already assembled, emulator already booted.
set +e
adb install -r -t app/build/outputs/apk/production/debug/app-production-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am instrument -w \
  -e class sy.medpro.watani.crawl.CrawlProofTest,sy.medpro.watani.crawl.LockedCrawlProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-crawl.txt 2>&1
cat instrument-crawl.txt
if grep -q "^OK (" instrument-crawl.txt; then
  code=0
else
  code=1
fi
mkdir -p crawl_screenshots
for f in $(adb shell ls /storage/emulated/0/Android/data/sy.medpro.watani/files/ 2>/dev/null | tr -d "\r" | grep -E "^(crawl|locked)[_-].*\.(png|jsonl)$"); do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f crawl_screenshots/$f 2>/dev/null || true
  size=$(stat -c%s "crawl_screenshots/$f" 2>/dev/null || echo 0)
  if [ "$size" -lt 1000 ]; then
    adb exec-out run-as sy.medpro.watani cat /storage/emulated/0/Android/data/sy.medpro.watani/files/$f > crawl_screenshots/$f 2>/dev/null || true
  fi
done
ls -la crawl_screenshots/
expected=$(wc -l < crawl_screenshots/crawl-manifest.jsonl 2>/dev/null || echo 0)
actual=$(ls crawl_screenshots/crawl_*.png 2>/dev/null | wc -l)
echo "crawl screenshots: expected=$expected actual=$actual"
locked_expected=$(wc -l < crawl_screenshots/locked-manifest.jsonl 2>/dev/null || echo 0)
locked_actual=$(ls crawl_screenshots/locked_*.png 2>/dev/null | wc -l)
echo "locked screenshots: expected=$locked_expected actual=$locked_actual"
if [ "$expected" -lt 50 ] || [ "$actual" -ne "$expected" ] || [ "$locked_expected" -lt 14 ] || [ "$locked_actual" -ne "$locked_expected" ]; then
  echo "ERROR: crawl screenshot count mismatch" >&2
  code=1
fi
# 1.2.99: rate-calculator proof in the same emulator session —
# seeded inputs, four tabs tapped, four screenshots required.
adb shell am instrument -w \
  -e class sy.medpro.watani.ratecalc.RateCalcProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-ratecalc.txt 2>&1
cat instrument-ratecalc.txt
if ! grep -q "^OK (" instrument-ratecalc.txt; then
  echo "ERROR: ratecalc proof failed" >&2
  code=1
fi
for f in $(adb shell ls /storage/emulated/0/Android/data/sy.medpro.watani/files/ 2>/dev/null | tr -d "\r" | grep -E "^ratecalc_.*\.png$"); do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f crawl_screenshots/$f 2>/dev/null || true
done
ratecalc_actual=$(ls crawl_screenshots/ratecalc_*.png 2>/dev/null | wc -l)
echo "ratecalc screenshots: actual=$ratecalc_actual"
if [ "$ratecalc_actual" -lt 4 ]; then
  echo "ERROR: ratecalc screenshot count mismatch" >&2
  code=1
fi
# 1.2.99: profile calculator + wide quiz proof (portrait,
# landscape, celebration, wrong) in the same session.
adb shell am instrument -w \
  -e class sy.medpro.watani.proofs1299.Release1299ProofTest \
  sy.medpro.watani.test/androidx.test.runner.AndroidJUnitRunner \
  > instrument-1299.txt 2>&1
cat instrument-1299.txt
if ! grep -q "^OK (" instrument-1299.txt; then
  echo "ERROR: 1.2.99 proof failed" >&2
  code=1
fi
for f in $(adb shell ls /storage/emulated/0/Android/data/sy.medpro.watani/files/ 2>/dev/null | tr -d "\r" | grep -E "^1299_.*\.png$"); do
  adb pull /storage/emulated/0/Android/data/sy.medpro.watani/files/$f crawl_screenshots/$f 2>/dev/null || true
done
proof1299_actual=$(ls crawl_screenshots/1299_*.png 2>/dev/null | wc -l)
echo "1.2.99 proof screenshots: actual=$proof1299_actual"
if [ "$proof1299_actual" -lt 7 ]; then
  echo "ERROR: 1.2.99 screenshot count mismatch" >&2
  code=1
fi
adb logcat -d -v threadtime > logcat-crawl.txt 2>/dev/null || true
adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
sleep 2
pkill -9 -f 'qemu-system' >/dev/null 2>&1 || true
pkill -9 -f 'netsimd' >/dev/null 2>&1 || true
pkill -9 -f 'crashpad_handler' >/dev/null 2>&1 || true
exit $code
