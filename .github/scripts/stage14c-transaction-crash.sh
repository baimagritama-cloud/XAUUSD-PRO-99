#!/usr/bin/env bash
set -Eeuo pipefail
adb shell am instrument -w -r -e class 'com.xauusdpro99.data.candle.TransactionCrashTest#seedAndInterrupt' com.xauusdpro99.test/androidx.test.runner.AndroidJUnitRunner > crash-seed.txt 2>&1 &
seed=$!
ready=""
for i in $(seq 1 120); do
  ready=$(adb shell run-as com.xauusdpro99 cat files/transaction-ready 2>/dev/null | tr -d '\r' || true)
  if echo "$ready" | grep -Eq '^READY [0-9]+ 1002$'; then break; fi
  sleep 1
done
echo "$ready" | tee crash-marker.txt
echo "$ready" | grep -Eq '^READY [0-9]+ 1002$'
pid=$(echo "$ready" | awk '{print $2}')
adb shell pidof com.xauusdpro99 | tr -d '\r' | tr ' ' '\n' | grep -Fx "$pid"
adb shell am force-stop com.xauusdpro99
wait "$seed" || true
if adb shell pidof com.xauusdpro99 | tr -d '\r' | tr ' ' '\n' | grep -Fx "$pid"; then exit 1; fi
echo "PROCESS_TERMINATED $pid" | tee -a crash-marker.txt
adb shell am instrument -w -r -e class 'com.xauusdpro99.data.candle.TransactionCrashTest#recover' com.xauusdpro99.test/androidx.test.runner.AndroidJUnitRunner > crash-recovery.txt
cat crash-recovery.txt
grep -F 'OK (1 test)' crash-recovery.txt
