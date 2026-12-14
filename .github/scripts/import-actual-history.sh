#!/usr/bin/env bash
set -Eeuo pipefail
src="${1:?Supply directory of actual archives named seconds-year.json.gz}"
test -d "$src"
shopt -s nullglob
files=("$src"/*.json.gz)
test "${#files[@]}" -gt 0
adb wait-for-device
adb shell run-as com.xauusdpro99 mkdir -p files/actual-history
for f in "${files[@]}"; do
  name="$(basename "$f")"
  [[ "$name" =~ ^(60|300|900|3600|14400|86400)-[0-9]{4}\.json\.gz$ ]]
  gzip -t "$f"
  adb shell -T run-as com.xauusdpro99 sh -c "'cat > files/actual-history/$name'" < "$f"
done
mkdir -p artifacts/diagnostics
adb shell am instrument -w -r -e class com.xauusdpro99.ActualHistoryImportTest com.xauusdpro99.test/androidx.test.runner.AndroidJUnitRunner | tee artifacts/diagnostics/actual-history-instrumentation.txt
adb exec-out run-as com.xauusdpro99 cat files/actual-history/actual-history-report.tsv > artifacts/diagnostics/actual-history-report.tsv
grep -q 'OK (1 test)' artifacts/diagnostics/actual-history-instrumentation.txt
test -s artifacts/diagnostics/actual-history-report.tsv
