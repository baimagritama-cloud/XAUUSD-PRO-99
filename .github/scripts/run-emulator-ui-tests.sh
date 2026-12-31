#!/usr/bin/env bash
set -Eeuo pipefail

mkdir -p artifacts/diagnostics artifacts/ui-screenshots
scope="${UI_TEST_SCOPE:-offline-main}"
live_stage=setup

LIVE_LOGCAT_PID=""
LIVE_WATCHER_PID=""

start_live_evidence_capture() {
  local stage="$1"
  local dir="artifacts/diagnostics/${stage}-live"
  mkdir -p "$dir"

  # Keep a continuous logcat stream while Gradle/UTP is running. UTP uninstalls
  # the test APK during teardown, before the Gradle command returns on failure.
  adb logcat -b all -v threadtime > "$dir/logcat-live.txt" 2>&1 &
  LIVE_LOGCAT_PID=$!

  # Avoid concurrent package-manager and run-as polling during instrumentation.
  # Host-only sampling survives loss of the emulator/ADB transport.
  (
    while true; do
      date -u
      free -m
      ps -eo pid,ppid,rss,stat,comm --sort=-rss | head -20 || true
      for f in memory.events memory.current memory.peak memory.max; do
        printf '%s: ' "$f"
        cat "/sys/fs/cgroup/$f" 2>/dev/null || true
      done
      sleep 5
    done
  ) > "$dir/host-resources-live.txt" 2>&1 &
  LIVE_WATCHER_PID=$!
}

stop_live_evidence_capture() {
  if [[ -n "${LIVE_WATCHER_PID:-}" ]]; then
    kill "$LIVE_WATCHER_PID" 2>/dev/null || true
    wait "$LIVE_WATCHER_PID" 2>/dev/null || true
    LIVE_WATCHER_PID=""
  fi
  if [[ -n "${LIVE_LOGCAT_PID:-}" ]]; then
    kill "$LIVE_LOGCAT_PID" 2>/dev/null || true
    wait "$LIVE_LOGCAT_PID" 2>/dev/null || true
    LIVE_LOGCAT_PID=""
  fi
}

collect_diagnostics() {
  local result="${1:-unknown}"
  set +e
  echo "Collecting emulator diagnostics (exit=$result)"
  {
    date -u
    free -h
    ps -eo pid,ppid,rss,stat,comm --sort=-rss | head -35
    for f in memory.events memory.current memory.peak memory.max; do
      echo "=== $f ==="
      cat "/sys/fs/cgroup/$f" 2>/dev/null || true
    done
    sudo -n dmesg -T 2>/dev/null | tail -100 || true
  } > artifacts/diagnostics/host-failure-resources.txt 2>&1
  # Capture native emulator crash metadata before ADB-dependent diagnostics.
  {
    date -u
    timeout 10 ss -ltnp | grep -E ':(5554|5555|5037)[[:space:]]' || true
    timeout 15 emulator -version || true
    timeout 15 coredumpctl --no-pager list qemu-system-x86_64 || true
    timeout 15 sudo -n journalctl -k --no-pager -n 150 || true
    for dir in /tmp/android-runner /var/crash; do
      if [[ -d "$dir" ]]; then
        timeout 15 find "$dir" -maxdepth 3 -type f -printf '%TY-%Tm-%Td %TH:%TM:%TS %s %p\n' || true
      fi
    done
  } > artifacts/diagnostics/native-emulator-crash-metadata.txt 2>&1
  timeout 10 adb get-state > artifacts/diagnostics/adb-failure-state.txt 2>&1 || true
  timeout 30 adb devices -l > artifacts/diagnostics/adb-devices.txt 2>&1
  timeout 30 adb version > artifacts/diagnostics/adb-version.txt 2>&1
  timeout 30 adb shell getprop > artifacts/diagnostics/device-properties.txt 2>&1
  timeout 30 adb logcat -b all -d -v threadtime > artifacts/diagnostics/logcat-all.txt 2>&1
  timeout 30 adb shell dumpsys cpuinfo > artifacts/diagnostics/cpuinfo.txt 2>&1
  timeout 30 adb shell dumpsys meminfo > artifacts/diagnostics/meminfo.txt 2>&1
  timeout 30 adb shell dumpsys activity processes > artifacts/diagnostics/activity-processes.txt 2>&1
  timeout 30 adb shell dumpsys activity services com.xauusdpro99 > artifacts/diagnostics/activity-services.txt 2>&1
  timeout 30 adb shell pm list instrumentation > artifacts/diagnostics/instrumentations.txt 2>&1

  {
    echo "=== instrumentation runner private cache ==="
    adb shell run-as com.xauusdpro99 ls -lR cache/ui-screenshots 2>&1
    echo "=== instrumentation runner external files (diagnostic only) ==="
    adb shell ls -lR /sdcard/Android/data/com.xauusdpro99.test/files/ui-screenshots 2>&1
  } > artifacts/diagnostics/device-screenshot-files.txt

  export_instrumentation_evidence || true

  timeout 30 adb shell dumpsys activity activities > artifacts/diagnostics/activity-activities.txt 2>&1
  echo "Collected screenshot and hierarchy files:"
  find artifacts/ui-screenshots -type f \( -name '*.png' -o -name '*.xml' \) -print 2>/dev/null
  return 0
}

# Export files written by the instrumentation runner's private cache. This avoids
# relying on ExternalFilesDir, which can be null on headless emulator images.
export_instrumentation_evidence() {
  mkdir -p artifacts/ui-screenshots/instrumentation
  if adb shell run-as com.xauusdpro99 test -d cache/ui-screenshots; then
    adb exec-out run-as com.xauusdpro99 tar -C cache -cf - ui-screenshots \
      | tar -xf - -C artifacts/ui-screenshots/instrumentation
  else
    echo "Instrumentation screenshot cache not found; listing runner cache:"
    adb shell run-as com.xauusdpro99 ls -la cache || true
    return 1
  fi
}

# Collect the large diagnostic bundle only when this script fails.
on_exit() {
  local exit_code=$?
  trap - EXIT
  stop_live_evidence_capture
  if [[ "$exit_code" -ne 0 ]]; then
    if [[ "$scope" == "actual-live" ]]; then
      # Exact test failure plus independent REST evidence (never assert market closed from 404).
      if [[ "$live_stage" == "stage8-network" ]] && grep -Fq "Actual live baseline unavailable" artifacts/diagnostics/stage8-network-instrumentation.txt 2>/dev/null; then
        python3 .github/scripts/probe-live-provider.py artifacts/diagnostics/provider-after-failure.json || true
        python3 .github/scripts/probe-live-provider.py --classify artifacts/diagnostics/provider-before-test.json artifacts/diagnostics/provider-after-failure.json > artifacts/diagnostics/live-acceptance-status.txt || printf 'LIVE_ACCEPTANCE_FAILED_UNVERIFIED: baseline classification unavailable\n' > artifacts/diagnostics/live-acceptance-status.txt
      else
        printf 'LIVE_ACCEPTANCE_FAILED_UNVERIFIED: stage=%s exit=%s\n' "$live_stage" "$exit_code" > artifacts/diagnostics/live-acceptance-status.txt
      fi
      cat artifacts/diagnostics/live-acceptance-status.txt || true
    fi
    collect_diagnostics "$exit_code"
  fi
  exit "$exit_code"
}
trap on_exit EXIT

adb start-server
timeout 120 adb wait-for-device

# Require six consecutive healthy probes with the same system_server PID.
wait_for_stable_framework() {
  local stage="$1" deadline=$((SECONDS + 360)) stable=0
  local boot pkg activity connectivity packages pid previous_pid=""
  local log="artifacts/diagnostics/${stage}-framework-readiness.txt"
  while (( SECONDS < deadline )); do
    boot=$(timeout 10 adb shell getprop sys.boot_completed 2>&1 | tr -d '\r' || true)
    pkg=$(timeout 10 adb shell service check package 2>&1 | tr -d '\r' || true)
    activity=$(timeout 10 adb shell service check activity 2>&1 | tr -d '\r' || true)
    connectivity=$(timeout 10 adb shell service check connectivity 2>&1 | tr -d '\r' || true)
    pid=$(timeout 10 adb shell pidof system_server 2>/dev/null | tr -d '\r' || true)
    packages=$(timeout 15 adb shell pm path android 2>&1 | tr -d '\r' || true)
    if [[ "$boot" == "1" && "$pkg" == "Service package: found" && "$activity" == "Service activity: found" && "$connectivity" == "Service connectivity: found" && "$pid" =~ ^[0-9]+$ && "$packages" == package:* ]]; then
      if [[ "$pid" == "$previous_pid" ]]; then
        stable=$((stable + 1))
      else
        stable=1
      fi
    else
      stable=0
    fi
    previous_pid="$pid"
    printf '%s stable=%s boot=%s pid=%s package=%s activity=%s connectivity=%s pm=%s\n' "$(date -u +%FT%TZ)" "$stable" "$boot" "$pid" "$pkg" "$activity" "$connectivity" "$packages" >> "$log"
    if (( stable >= 6 )); then
      echo "Framework stable for $stage (six consecutive probes)."
      return 0
    fi
    sleep 5
  done
  echo "Android framework failed stability gate for $stage; see $log"
  return 22
}

timeout 30 adb logcat -b all -d -v threadtime > artifacts/diagnostics/pre-stage1-logcat.txt 2>&1 || true
wait_for_stable_framework stage1

# Install once and retain packages until evidence has been collected.
orchestrator=app/build/ci-test-apks/orchestrator-1.6.1.apk
services=app/build/ci-test-apks/test-services-1.6.0.apk
test -f "$orchestrator"
test -f "$services"
timeout 180 adb install -r -t "$services"
timeout 180 adb install -r -t "$orchestrator"
timeout 180 adb install -r -t app/build/outputs/apk/debug/app-debug.apk
timeout 180 adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
wait_for_stable_framework stage1-installed
timeout 30 adb shell dumpsys package androidx.test.orchestrator > artifacts/diagnostics/orchestrator-package.txt
timeout 30 adb shell dumpsys package androidx.test.services > artifacts/diagnostics/test-services-package.txt
timeout 30 adb shell dumpsys package queries > artifacts/diagnostics/package-visibility.txt
grep -F 'OrchestratorService' artifacts/diagnostics/orchestrator-package.txt
timeout 30 adb shell pm list instrumentation > artifacts/diagnostics/installed-instrumentations.txt
grep -F 'com.xauusdpro99.test/androidx.test.runner.AndroidJUnitRunner' artifacts/diagnostics/installed-instrumentations.txt

run_orchestrated() {
  local stage="$1" method="$2" result=0
  local test_class="${3:-com.xauusdpro99.SixPageUiTest}"
  local output="artifacts/diagnostics/${stage}-instrumentation.txt"
  echo "BEGIN instrumentation $stage: $test_class#$method"
  timeout "${instrumentation_timeout:-600}" adb shell 'CLASSPATH=$(pm path androidx.test.services | cut -d: -f2) app_process / androidx.test.services.shellexecutor.ShellMain am instrument -w -r -e class '"$test_class#$method"' -e targetInstrumentation com.xauusdpro99.test/androidx.test.runner.AndroidJUnitRunner androidx.test.orchestrator/androidx.test.orchestrator.AndroidTestOrchestrator' > "$output" 2>&1 || result=$?
  cat "$output"
  [[ "$result" -eq 0 ]] || return "$result"
  if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=|INSTRUMENTATION_STATUS_CODE: -[12]' "$output"; then
    return 1
  fi
  grep -Eq 'OK \(1 test\)|Tests found: 1,[[:space:]]*Tests run: 1,[[:space:]]*Failures: 0' "$output"
}

# Collect TTS availability before any UI assertion can abort the run.
{
  adb shell wm size
  adb shell wm density
  adb shell cmd package query-services --brief -a android.intent.action.TTS_SERVICE
  adb shell settings get secure tts_default_synth
  adb shell pm list packages | grep -Ei 'tts|speech|pico' || true
} > artifacts/diagnostics/pre-ui-tts-and-display.txt 2>&1 || true
cat artifacts/diagnostics/pre-ui-tts-and-display.txt

# Independent matrix jobs: each legacy gate has a single designated scope,
# except the common boot receiver assertion required by both recovery scopes.
case "$scope" in
  candidate-history)
    # Candidate history tests are not covered by the explicit SixPageUiTest allowlist.
    # Each named method must actually execute one passing test; no synthetic fixture is live acceptance.
    wait_for_stable_framework stage-local-history
    run_orchestrated local-history-rejectsDuplicateTimestampField rejectsDuplicateTimestampField com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsDuplicatePriceField rejectsDuplicatePriceField com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsMissingAskClose rejectsMissingAskClose com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsNegativePrice rejectsNegativePrice com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsInvalidBidGeometry rejectsInvalidBidGeometry com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsInvalidAskGeometry rejectsInvalidAskGeometry com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsMisalignedTimestamp rejectsMisalignedTimestamp com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsRepeatedBar rejectsRepeatedBar com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsEmptyArray rejectsEmptyArray com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-rejectsTrailingDocument rejectsTrailingDocument com.xauusdpro99.LocalHistoryCandidateValidationTest
    run_orchestrated local-history-duplicateRollsBackEntireBatch duplicateRollsBackEntireBatch com.xauusdpro99.LocalHistoryStagingTest
    run_orchestrated local-history-validImportAndInvalidBatchIsolation validImportAndInvalidBatchIsolation com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-auto-seed-restart automaticSeedReusesIdenticalRowsAcrossRestartAndProtectsOtherData com.xauusdpro99.AutomaticLocalHistoryTest
    run_orchestrated local-history-auto-seed-rollback conflictOrIncompleteBundleNeverChangesExistingStaging com.xauusdpro99.AutomaticLocalHistoryTest
    run_orchestrated local-history-bundled-seed bundledStreamIsVerifiedRestoredOnFreshDatabaseAndIdempotent com.xauusdpro99.AutomaticLocalHistoryTest
    run_orchestrated local-history-importAutomaticallyStagesCompleteDerivedBuckets importAutomaticallyStagesCompleteDerivedBuckets com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-derivedConflictRollsBackEntireImport derivedConflictRollsBackEntireImport com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-allTimeframesAndBoundedReadback allTimeframesAndBoundedReadback com.xauusdpro99.LocalHistoryReadbackCoverageTest
    run_orchestrated local-history-emptyDatabaseReportsAllTwelveTimeframes emptyDatabaseReportsAllTwelveTimeframes com.xauusdpro99.LocalHistoryEmptyCoverageTest
    run_orchestrated local-history-reopenPreservesAllTimeframesAndPrices reopenPreservesAllTimeframesAndPrices com.xauusdpro99.LocalHistoryPersistenceTest
    run_orchestrated local-history-splitFilesCompletePreviouslyPartialBuckets splitFilesCompletePreviouslyPartialBuckets com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-repeatedAndOverlappingFilesRejectAtomically repeatedAndOverlappingFilesRejectAtomically com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-corruptedGzipPreservesStaging corruptedGzipPreservesStaging com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-differentSourcesNeverCompleteEachOthersBuckets differentSourcesNeverCompleteEachOthersBuckets com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-streamingBatchBoundaryRetainsAllDerivedCandles streamingBatchBoundaryRetainsAllDerivedCandles com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-malformedLateRecordRollsBackEarlierChunks malformedLateRecordRollsBackEarlierChunks com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-lateDatabaseConflictRollsBackEarlierChunks lateDatabaseConflictRollsBackEarlierChunks com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-damagedGzipTrailerRollsBackStagedChunks damagedGzipTrailerRollsBackStagedChunks com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-realisticSizedM1FixtureImportsAndReopens realisticSizedM1FixtureImportsAndReopens com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-m15-h4-cross-file m15AndH4SplitFilesCompleteOnlySameBucket com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-audit-tsv auditTsvReportsBoundedCountsAndIsolatedTimestampRange com.xauusdpro99.LocalHistoryImportTest
    run_orchestrated local-history-stagedWeeklyHasExactBidAskAndUnverifiedProvenance stagedWeeklyHasExactBidAskAndUnverifiedProvenance com.xauusdpro99.LocalHistoryWeeklyProvenanceTest
    run_orchestrated local-history-incompleteOpenAndDifferentSourceWeeksDoNotStage incompleteOpenAndDifferentSourceWeeksDoNotStage com.xauusdpro99.LocalHistoryWeeklyProvenanceTest
    run_orchestrated local-history-provenanceConflictRollsBackNewWeeklyCandle provenanceConflictRollsBackNewWeeklyCandle com.xauusdpro99.LocalHistoryWeeklyProvenanceTest
    run_orchestrated local-history-gapsStayUnclassifiedAndCrossedRowsAreReported gapsStayUnclassifiedAndCrossedRowsAreReported com.xauusdpro99.LocalHistoryQualityAuditTest
    run_orchestrated local-history-comparesAllEightFieldsAndSeparatesPartialOrMissingTargets comparesAllEightFieldsAndSeparatesPartialOrMissingTargets com.xauusdpro99.LocalHistoryQualityAuditTest
    run_orchestrated local-history-emptyOrOtherSourceNeverClaimsPriceParity emptyOrOtherSourceNeverClaimsPriceParity com.xauusdpro99.LocalHistoryQualityAuditTest
    run_orchestrated local-history-invalid-quality invalidGeometryOrMisalignmentDoesNotAbortAuditOrClaimParity com.xauusdpro99.LocalHistoryQualityAuditTest
    run_orchestrated local-history-allTwelveCandidateTimeframesRemainStaleWithNumericWarmup allTwelveCandidateTimeframesRemainStaleWithNumericWarmup com.xauusdpro99.LocalHistoryResearchAuditTest
    run_orchestrated local-history-exactUtcComparisonNeverApprovesDifferentFeedOrMissingOverlap exactUtcComparisonNeverApprovesDifferentFeedOrMissingOverlap com.xauusdpro99.LocalHistoryResearchAuditTest
    run_orchestrated local-history-nominalWeeklyRefusesMissingOrExtraDaysAndOpenWeek nominalWeeklyRefusesMissingOrExtraDaysAndOpenWeek com.xauusdpro99.LocalHistoryResearchAuditTest
    run_orchestrated local-history-bridgeGapIsNominalAndMissingEvidenceIsNotZero bridgeGapIsNominalAndMissingEvidenceIsNotZero com.xauusdpro99.LocalHistoryResearchAuditTest
    echo "LOCAL_HISTORY_FIXTURE_SUITE_PASSED 39 named methods; actual imported history acceptance separate"

    # New candidate UI actions; screenshots in debug subdirectory, not the standard 18.
    wait_for_stable_framework stage-local-history-picker
    run_orchestrated local-history-picker localHistoryPickerOpensAndCancels
    export_instrumentation_evidence
    wait_for_stable_framework stage-local-history-coverage
    run_orchestrated local-history-coverage localHistoryCoverageDialogListsAllTimeframes
    export_instrumentation_evidence
    wait_for_stable_framework stage-local-history-export
    run_orchestrated local-history-export localHistoryExportPickerCanCancel
    export_instrumentation_evidence
    wait_for_stable_framework stage-local-history-quality-export
    run_orchestrated local-history-quality-export localHistoryQualityExportPickerCanCancel
    export_instrumentation_evidence
    adb logcat -b all -d -v threadtime > artifacts/diagnostics/candidate-history-logcat.txt
    printf '%s\n' 'CANDIDATE_HISTORY_INSTRUMENTATION_PASSED; actual market acceptance separate' | tee artifacts/diagnostics/candidate-history-status.txt
    exit 0
    ;;
  premium-resolution)
    # A renderer/instrumentation crash must not block main market/lifecycle coverage.
    # Each named resolution retains both orientations and all native layout assertions.
    for resolution in Hd Fhd Qhd 4k; do
      stage="premium-resolution-$resolution"
      wait_for_stable_framework "$stage"
      start_live_evidence_capture "$stage"
      run_orchestrated "$stage" "premiumResolution$resolution" com.xauusdpro99.SixPageUiTest
      stop_live_evidence_capture
      export_instrumentation_evidence
    done
    python3 - <<'PY'
import pathlib, struct
root = pathlib.Path("artifacts/ui-screenshots/instrumentation/ui-screenshots/premium-resolution")
for width, height in ((720, 1280), (1080, 1920), (1440, 2560), (2160, 3840)):
    for orientation in ("portrait", "landscape"):
        name = f"{width}x{height}_{orientation}"
        expected = (width, height) if orientation == "portrait" else (height, width)
        path = root / (name + ".png")
        with path.open("rb") as stream:
            header = stream.read(24)
        assert header[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack(">II", header[16:24]) == expected, path
        for suffix in (".xml", "-gfxinfo.txt", "-frame-summary.txt", "-memory.txt", "-cpu.txt", "-battery.txt", "-power.txt"):
            artifact = root / (name + suffix)
            assert artifact.is_file() and artifact.stat().st_size > 0, artifact
        print("PREMIUM_RESOLUTION_EVIDENCE_VERIFIED", name, expected)
PY
    echo "PREMIUM_RESOLUTION_SCOPE_PASSED; all eight configurations verified" | tee artifacts/diagnostics/premium-resolution-status.txt
    exit 0
    ;;
  provider-history)
    wait_for_stable_framework stage5
    start_live_evidence_capture stage5
    run_orchestrated stage5 auditActualHistory com.xauusdpro99.data.candle.ActualHistoryAuditTest
    stop_live_evidence_capture
    adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage5-logcat.txt
    adb exec-out run-as com.xauusdpro99 cat cache/actual-history-audit.tsv > artifacts/diagnostics/actual-history-audit.tsv
    test "$(wc -l < artifacts/diagnostics/actual-history-audit.tsv)" -eq 14
    cat artifacts/diagnostics/actual-history-audit.tsv
    adb exec-out run-as com.xauusdpro99 cat cache/actual-indicator-audit.tsv > artifacts/diagnostics/actual-indicator-audit.tsv
    test "$(wc -l < artifacts/diagnostics/actual-indicator-audit.tsv)" -eq 13
    cat artifacts/diagnostics/actual-indicator-audit.tsv
    echo "PROVIDER_HISTORY_AUDIT_EXECUTED; inspect coverage and validation reports independently, not LIVE quote acceptance." | tee artifacts/diagnostics/provider-history-status.txt
    exit 0
    ;;
  offline-main|actual-live) ;;
  *) echo "Unknown UI_TEST_SCOPE: $scope"; exit 1 ;;
esac

if [[ "$scope" == "offline-main" ]]; then
# Fresh-install empty history gate before other tests create notification records.
start_live_evidence_capture stage0-empty-history
run_orchestrated stage0-empty-history emptyNotificationHistoryOnFreshInstall
stop_live_evidence_capture
export_instrumentation_evidence
echo "STAGE 0 PASSED: empty notification history open/close/reopen."

# Real chart gesture and drawing fixture (isolated from live data and notifications).
run_orchestrated chart-zone-boundary-price togglesOnlyTouchedZoneAcrossTimeframes com.xauusdpro99.ZoneBoundaryChartInstrumentTest
run_orchestrated chart-live-price quoteMovesAcrossAllTimeframesWithoutChangingClosedCandles com.xauusdpro99.LivePriceChartInstrumentTest
run_orchestrated chart-ichimoku-fixture ichimokuRendersClosedCandlesAndForwardCloudOnAllTwelveTimeframes com.xauusdpro99.LivePriceChartInstrumentTest
wait_for_stable_framework chart-ichimoku-toggle
run_orchestrated chart-ichimoku-toggle ichimokuIndependentToggleAndSymmetricLayout
adb logcat -d -s ChartUiTest:I '*:S' | tee artifacts/diagnostics/chart-ichimoku-toggle-logcat.txt
grep -F 'ICHIMOKU_INDEPENDENT_TOGGLE_SYMMETRIC_LAYOUT_ROTATION_VERIFIED' artifacts/diagnostics/chart-ichimoku-toggle-logcat.txt
export_instrumentation_evidence
# #1019 captured all six landscape pages, then the single 600s
# process expired before portrait evidence. Require both independent
# orientations with their own bounded budget and preserve all native assertions.
wait_for_stable_framework robotic-4d-landscape
start_live_evidence_capture robotic-4d-landscape
instrumentation_timeout=900 run_orchestrated robotic-4d-landscape raisedGoldPanelsLandscape
stop_live_evidence_capture
adb logcat -d -s ChartUiTest:I '*:S' | tee artifacts/diagnostics/robotic-4d-landscape-logcat.txt
grep -F 'RAISED_GOLD_CHASSIS_ALL_SIX_PAGES_LANDSCAPE_VERIFIED' artifacts/diagnostics/robotic-4d-landscape-logcat.txt
export_instrumentation_evidence
wait_for_stable_framework robotic-4d-portrait
start_live_evidence_capture robotic-4d-portrait
instrumentation_timeout=900 run_orchestrated robotic-4d-portrait raisedGoldPanelsPortrait
stop_live_evidence_capture
adb logcat -d -s ChartUiTest:I '*:S' | tee artifacts/diagnostics/robotic-4d-layout-logcat.txt
grep -F 'RAISED_GOLD_CHASSIS_ALL_SIX_PAGES_PORTRAIT_VERIFIED' artifacts/diagnostics/robotic-4d-layout-logcat.txt
export_instrumentation_evidence
python3 - artifacts/ui-screenshots/instrumentation/ui-screenshots/robotic-4d <<'PY'
import pathlib, struct, sys
root = pathlib.Path(sys.argv[1])
pages = ("live_chart", "market_journey", "indicator_center", "signal_center", "news", "notifications")
for orientation in ("landscape", "portrait"):
    files = sorted(root.glob(orientation + "_*.png"))
    assert len(files) == 6, (orientation, files)
    for page in pages:
        file = root / (orientation + "_" + page + ".png")
        with file.open("rb") as stream:
            header = stream.read(24)
        assert header[:8] == b"\x89PNG\r\n\x1a\n", file
        w, h = struct.unpack(">II", header[16:24])
        assert min(w, h) > 0 and (w > h if orientation == "landscape" else h > w), (file, w, h)
        print("ROBOTIC_4D_NATIVE_PAGE_VERIFIED", file, w, h)
print("RAISED_GOLD_CHASSIS_ALL_SIX_PAGES_BOTH_ORIENTATIONS_VERIFIED")
PY

# Stage 1: independently test both orientations.
echo "STAGE 1/2: six-page landscape UI test"
start_live_evidence_capture stage1
# Full HD landscape: Android wm size uses natural portrait orientation.
display_size=$(adb shell wm size | tr -d '\r')
original_size=$(printf '%s\n' "$display_size" | sed -n 's/^Override size: //p')
physical_size=$(printf '%s\n' "$display_size" | sed -n 's/^Physical size: //p')
original_density=$(adb shell wm density | tr -d '\r' | sed -n 's/^Override density: //p')
changed_size=false
if [[ "${original_size:-$physical_size}" != 1080x1920 ]]; then
  adb shell wm size 1080x1920
  changed_size=true
fi
adb shell wm density 160
wait_for_stable_framework stage1-full-hd
# Test each Full HD interaction group under its own bounded timeout.
# All groups and six-page rendering are required; no failed assertions are bypassed.
instrumentation_timeout=900 run_orchestrated stage1-chart-controls fullHdLandscapeChartControls
export_instrumentation_evidence
instrumentation_timeout=900 run_orchestrated stage1-chart-selectors fullHdLandscapeChartSelectors
export_instrumentation_evidence
instrumentation_timeout=900 run_orchestrated stage1-chart-gestures fullHdLandscapeChartGestures
export_instrumentation_evidence
instrumentation_timeout=900 run_orchestrated stage1 allSixPagesRenderInLandscape
stop_live_evidence_capture
if [[ "$changed_size" == true ]]; then adb shell wm size "${original_size:-reset}"; fi
adb shell wm density "${original_density:-reset}"
wait_for_stable_framework stage1-display-restored

# Each orientation has its own bounded run. #1041 reached 11/12 portrait
# screenshot/XML pairs before the 600s instrumentation timeout (exit 124).
# Match the existing Full HD group budget; preserve every real tap and assertion.
instrumentation_timeout=900 run_orchestrated premium-timeframes-portrait premiumPortraitTimeframeVisualEvidence com.xauusdpro99.SixPageUiTest
export_instrumentation_evidence
instrumentation_timeout=900 run_orchestrated premium-timeframes-landscape premiumLandscapeTimeframeVisualEvidence com.xauusdpro99.SixPageUiTest
export_instrumentation_evidence
for orientation in portrait landscape; do
  for tf in M1 M2 M3 M5 M15 M30 H1 H4 H8 H12 D1 W1; do
    test -s "artifacts/ui-screenshots/instrumentation/ui-screenshots/premium-timeframes/${orientation}_${tf}.png"
    test -s "artifacts/ui-screenshots/instrumentation/ui-screenshots/premium-timeframes/${orientation}_${tf}.xml"
  done
done

# Export screenshots immediately, before another instrumentation invocation can
# alter the runner package's private cache.
export_instrumentation_evidence
find artifacts/ui-screenshots/instrumentation -type f -print

evidence_root="artifacts/ui-screenshots/instrumentation/ui-screenshots"
verify_page_evidence() {
  local directory="$1" orientation="$2" count page
  count=$(find "$directory" -maxdepth 1 -type f -name "${orientation}_*.png" | wc -l)
  echo "Evidence $directory ($orientation): expected 6, found $count"
  [[ "$count" -eq 6 ]] || return 1
  for page in live_chart market_journey indicator_center signal_center news notifications; do
    test -s "$directory/${orientation}_${page}.png" || return 1
    test -s "$directory/debug/${orientation}_${page}.xml" || return 1
  done
}
verify_page_evidence "$evidence_root" landscape
python3 - "$evidence_root" <<'PY'
import pathlib, struct, sys
files = sorted(pathlib.Path(sys.argv[1]).glob("landscape_*.png"))
assert len(files) == 6, files
for file in files:
    with file.open("rb") as stream:
        header = stream.read(24)
    assert header[:8] == b'\x89PNG\r\n\x1a\n', file
    assert struct.unpack(">II", header[16:24]) == (1920, 1080), file
    print("FULL_HD_VERIFIED", file)
PY
# UI #1020 reached the notification settings composite's 600s process deadline.
# Keep all original assertions and actual native interactions, each independent
# settings section has its own bounded deadline and exported evidence.
for audit_method in landscapeAlertSettingsAudit landscapeNotificationMasterCategoryAudit landscapeNotificationCooldownAudit landscapeNotificationHistoryVoiceChoicesAudit landscapeNotificationSessionCancelAudit landscapeNotificationRecoveryVoiceHistoryAudit; do
  wait_for_stable_framework "$audit_method"
  start_live_evidence_capture "$audit_method"
  instrumentation_timeout=900 run_orchestrated "$audit_method" "$audit_method"
  stop_live_evidence_capture
  export_instrumentation_evidence
done
# #1038 exhausted the 900s composite deadline during the actual battery
# dialog reopen, after six real screenshots. Run the two independent
# compact page groups with their own bounded instrumentation deadlines.
# Keep every native assertion and require both groups and all six screenshots.
for compact_method in compactChartAndAnalysisPages compactSignalNewsNotificationPages; do
  wait_for_stable_framework "$compact_method"
  start_live_evidence_capture "$compact_method"
  instrumentation_timeout=900 run_orchestrated "$compact_method" "$compact_method"
  stop_live_evidence_capture
  export_instrumentation_evidence
done
verify_page_evidence "$evidence_root/compact-4x3" landscape
echo "COMPACT_NAVIGATION_VERIFIED (both page groups)"
echo "STAGE 1B: six-page portrait UI test"
# #1018 completed selectors, real pinch/drag and both pan limits but the
# 600s composite expired during the real chart-level dialog reopen. As
# with landscape, require every equivalent subgroup rather than letting
# cumulative emulator latency consume one shared 600s budget.
wait_for_stable_framework stage1-portrait
start_live_evidence_capture stage1-portrait-selectors
instrumentation_timeout=900 run_orchestrated stage1-portrait-selectors standardPortraitChartSelectors
stop_live_evidence_capture
export_instrumentation_evidence
# Keep native portrait chat assertions in their own bounded test; the
# selector pass must still succeed before chat, gestures and all six pages.
wait_for_stable_framework stage1-portrait-chat
start_live_evidence_capture stage1-portrait-chat
instrumentation_timeout=900 run_orchestrated stage1-portrait-chat standardPortraitMarketChat
stop_live_evidence_capture
export_instrumentation_evidence
wait_for_stable_framework stage1-portrait-gestures
start_live_evidence_capture stage1-portrait-gestures
instrumentation_timeout=900 run_orchestrated stage1-portrait-gestures standardPortraitChartGestures
stop_live_evidence_capture
export_instrumentation_evidence
wait_for_stable_framework stage1-portrait-pages
start_live_evidence_capture stage1-portrait-pages
instrumentation_timeout=900 run_orchestrated stage1-portrait standardPortraitSixPagesEvidence
stop_live_evidence_capture
adb logcat -d -s ChartUiTest:I '*:S' | tee artifacts/diagnostics/standard-portrait-logcat.txt
grep -F 'STANDARD_PORTRAIT_SIX_PAGES_VERIFIED' artifacts/diagnostics/standard-portrait-logcat.txt
export_instrumentation_evidence
verify_page_evidence "$evidence_root" landscape
verify_page_evidence "$evidence_root" portrait
verify_page_evidence "$evidence_root/compact-4x3" landscape
# Preserve Stage 1's reports and logcat before Stage 2 can replace Gradle outputs.
mkdir -p artifacts/diagnostics/stage1-test-results artifacts/diagnostics/stage1-test-reports
if [[ -d app/build/outputs/androidTest-results/connected ]]; then
  cp -a app/build/outputs/androidTest-results/connected/. artifacts/diagnostics/stage1-test-results/
fi
if [[ -d app/build/reports/androidTests/connected ]]; then
  cp -a app/build/reports/androidTests/connected/. artifacts/diagnostics/stage1-test-reports/
fi
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage1-logcat.txt 2>&1
adb logcat -c

echo "STAGE 1 PASSED: all eighteen standard landscape, portrait and compact 4:3 page screenshots captured."

# Stage 2: independently verify the production Foreground Service and SignalR
# lifecycle while the app task is backgrounded. No feature is disabled or mocked.
wait_for_stable_framework stage2
echo "STAGE 2/2: live market and Background Monitoring integration test"
start_live_evidence_capture stage2
run_orchestrated stage2 liveMarketAndBackgroundMonitoringRemainActiveAfterLeavingApp
stop_live_evidence_capture

# Preserve Stage 2's independent test reports and logcat as separate evidence.
mkdir -p artifacts/diagnostics/stage2-test-results artifacts/diagnostics/stage2-test-reports
if [[ -d app/build/outputs/androidTest-results/connected ]]; then
  cp -a app/build/outputs/androidTest-results/connected/. artifacts/diagnostics/stage2-test-results/
fi
if [[ -d app/build/reports/androidTests/connected ]]; then
  cp -a app/build/reports/androidTests/connected/. artifacts/diagnostics/stage2-test-reports/
fi
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage2-logcat.txt 2>&1

echo "STAGE 2 PASSED: Background Monitoring integration assertions completed."
wait_for_stable_framework stage3
{
  echo "=== Installed TTS services ==="
  adb shell cmd package query-services --brief -a android.intent.action.TTS_SERVICE
  echo "=== Default TTS engine ==="
  adb shell settings get secure tts_default_synth
  echo "=== TTS-related packages ==="
  adb shell pm list packages | grep -Ei 'tts|speech|pico' || true
} > artifacts/diagnostics/stage3-tts-engine.txt 2>&1 || true
cat artifacts/diagnostics/stage3-tts-engine.txt
 echo "STAGE 3: calendar notification and voice safety instrumentation"
start_live_evidence_capture stage3
run_orchestrated stage3 calendarNotificationDeliveryAndVoiceSafety
stop_live_evidence_capture
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage3-logcat.txt 2>&1
grep -E "NewsVoiceTest|VoiceEngine.*(Bell requested|TTS requested)" artifacts/diagnostics/stage3-logcat.txt | tail -60 || true
 echo "STAGE 3 PASSED: notification assertions; inspect TTS readiness and acceptance above; audible output not asserted."
wait_for_stable_framework stage4
start_live_evidence_capture stage4
run_orchestrated stage4 restoresClosedHistoryWithoutLiveFeed com.xauusdpro99.data.candle.CandleStoreRecoveryTest
wait_for_stable_framework stage4-rolling
run_orchestrated stage4-rolling rollingNativeWindowsAccumulateAcrossReopen com.xauusdpro99.data.candle.CandleStoreRecoveryTest
wait_for_stable_framework stage4-bounded-recovery
run_orchestrated stage4-bounded-recovery boundedRecoveryRepairsOnlyReturnedNativeKeysAcrossReopen com.xauusdpro99.data.candle.CandleStoreRecoveryTest
wait_for_stable_framework sqlite-backup-restore
run_orchestrated sqlite-backup-restore nativeBackupRestorePreservesExistingKeysAndRejectsTampering com.xauusdpro99.data.candle.LocalDatabaseProtectionTest
wait_for_stable_framework sqlite-backup-invalid-source
run_orchestrated sqlite-backup-invalid-source invalidSourceDoesNotReplaceLastGoodSnapshot com.xauusdpro99.data.candle.LocalDatabaseProtectionTest
wait_for_stable_framework sqlite-native-corruption
run_orchestrated sqlite-native-corruption ordinaryCandleStoreOpenPreservesCorruptNativeFileAndHealthyBackup com.xauusdpro99.data.candle.LocalDatabaseProtectionTest
adb logcat -d -s DatabaseProtection:I '*:S' | tee artifacts/diagnostics/sqlite-native-corruption-logcat.txt
grep -F 'NATIVE_NORMAL_OPEN_CORRUPTION_PRESERVED_VERIFIED' artifacts/diagnostics/sqlite-native-corruption-logcat.txt
wait_for_stable_framework sqlite-backup-wal
run_orchestrated sqlite-backup-wal physicalSnapshotKeepsWalCommittedRowsWhenSupported com.xauusdpro99.data.candle.LocalDatabaseProtectionTest
wait_for_stable_framework stage6-5-signal-distribution
run_orchestrated stage6-5-signal-distribution aggregatesDistributionsAndDstSessions com.xauusdpro99.data.signal.SignalDecisionStoreTest
wait_for_stable_framework stage6-6-signal-daily-statistics
run_orchestrated stage6-6-signal-daily-statistics aggregatesObservedDaysAcrossWibMidnight com.xauusdpro99.data.signal.SignalDecisionStoreTest
wait_for_stable_framework stage6-7-signal-frequency-fixture
run_orchestrated stage6-7-signal-frequency-fixture aggregatesTwelveEligibleDecisionsWithoutClaimingCoverage com.xauusdpro99.data.signal.SignalDecisionStoreTest
wait_for_stable_framework stage6-4-signal-growth
run_orchestrated stage6-4-signal-growth auditsDecisionLedgerGrowthAndQueryCost com.xauusdpro99.data.signal.SignalDecisionStoreTest
adb logcat -d -s SignalGrowthAudit:I '*:S' | tee artifacts/diagnostics/signal-growth-audit.txt
grep -F 'rows=100000' artifacts/diagnostics/signal-growth-audit.txt
wait_for_stable_framework stage6-4-signal-history-dialog
run_orchestrated stage6-4-signal-history-dialog signalHistoryDialogLifecycle
wait_for_stable_framework stage6-8-signal-scope
run_orchestrated stage6-8-signal-scope reportsSharedLedgerCoverageExplicitly com.xauusdpro99.data.signal.SignalDecisionStoreTest
wait_for_stable_framework stage6-8-signal-atomic
run_orchestrated stage6-8-signal-atomic atomicDecisionAcrossIndependentHelpers com.xauusdpro99.data.signal.SignalDecisionStoreTest
wait_for_stable_framework stage6-8-signal-rollback
run_orchestrated stage6-8-signal-rollback atomicRollbackDoesNotConsumeEligibility com.xauusdpro99.data.signal.SignalDecisionStoreTest
wait_for_stable_framework stage-alert-outcome-store
run_orchestrated stage-alert-outcome-store persistsAndMarksInterruptedWithoutReplacingObservedResults com.xauusdpro99.data.alert.AlertOutcomeStoreTest
wait_for_stable_framework stage-alert-outcome-dialog
run_orchestrated stage-alert-outcome-dialog liveAlertOutcomeAuditDialog com.xauusdpro99.SixPageUiTest
wait_for_stable_framework stage-candle-forecast-store
run_orchestrated stage-candle-forecast-store locksPredictionAndSettlesActualClosedCandle com.xauusdpro99.data.prediction.CandleForecastStoreTest
wait_for_stable_framework stage-m5-target-receipts
run_orchestrated stage-m5-target-receipts persistsOlderTargetsThroughRolloverRestartAndUpgrade com.xauusdpro99.data.prediction.M5TargetReceiptStoreTest
wait_for_stable_framework stage-header-pressure
run_orchestrated stage-header-pressure splitArabicAndPressurePanelsOnCompactAndWideHeaders com.xauusdpro99.BaimHeaderPressureTest
wait_for_stable_framework stage-forecast-drift-store
run_orchestrated stage-forecast-drift-store prospectiveRowsAndLegacyMigrations com.xauusdpro99.data.prediction.ForecastDriftStoreTest
adb logcat -d -s ForecastDrift:I '*:S' | tee artifacts/diagnostics/stage-forecast-drift-store-logcat.txt
grep -F 'FORECAST_DRIFT_SQLITE_CAUSAL_COHORTS_AND_MIGRATIONS_VERIFIED' artifacts/diagnostics/stage-forecast-drift-store-logcat.txt
wait_for_stable_framework stage-adaptive-accuracy-readback
run_orchestrated stage-adaptive-accuracy-readback verifiesStoredHourlyIssuanceWithoutRewriting com.xauusdpro99.data.prediction.AdaptiveAccuracyReadbackInstrumentTest
adb logcat -d -s AccuracyAudit:I '*:S' | tee artifacts/diagnostics/stage-adaptive-accuracy-readback-logcat.txt
grep -F 'ADAPTIVE_ACCURACY_STORED_D1_READONLY_VERIFIED' artifacts/diagnostics/stage-adaptive-accuracy-readback-logcat.txt
wait_for_stable_framework stage-prospective-direction-ledger
run_orchestrated stage-prospective-direction-ledger persistsFirstPairSettlesExactNativeAndPreservesAsOfAcrossRestart com.xauusdpro99.data.prediction.ProspectiveDirectionLedgerInstrumentTest
adb logcat -d -s AccuracyAudit:I '*:S' | tee artifacts/diagnostics/stage-prospective-direction-ledger-logcat.txt
grep -F 'PROSPECTIVE_DIRECTION_NATIVE_PAIR_RESTART_VERIFIED' artifacts/diagnostics/stage-prospective-direction-ledger-logcat.txt
wait_for_stable_framework candle-path-store
run_orchestrated candle-path-store locksZonesAndPersistsObservedOrderAfterReopen com.xauusdpro99.data.prediction.CandlePathStoreTest
wait_for_stable_framework stage-candle-forecast-dialog
run_orchestrated stage-candle-forecast-dialog nextCandleForecastAuditDialog com.xauusdpro99.SixPageUiTest
wait_for_stable_framework market-replay-store
run_orchestrated market-replay-store snapshotSurvivesReopenAndLaterClosedBar com.xauusdpro99.notification.MarketReplayStoreTest
wait_for_stable_framework market-replay-dialog
run_orchestrated market-replay-dialog marketReplayDialog com.xauusdpro99.SixPageUiTest
wait_for_stable_framework stage6-8-notification-atomic
# HD/FHD/QHD/4K runs on its own clean emulator scope; see the matrix.
run_orchestrated voice-lease-concurrent concurrentManualEnginesSpeakSequentially com.xauusdpro99.SixPageUiTest
wait_for_stable_framework forecast-target-voice
run_orchestrated forecast-target-voice forecastVoiceGroupsTargetAndUsesActualCallback com.xauusdpro99.SixPageUiTest
wait_for_stable_framework candle-path-voice
run_orchestrated candle-path-voice speaksBothZonesOnceAndRejectsStaleRequest com.xauusdpro99.data.prediction.CandlePathVoiceInstrumentTest
wait_for_stable_framework m1-forecast-voice
run_orchestrated m1-forecast-voice enabledM1SpeaksPreviewOnceWithoutBellOrPriceVoice com.xauusdpro99.voice.M1ForecastVoiceInstrumentTest
wait_for_stable_framework zone-presence-voice
run_orchestrated zone-presence-voice independentSwitchSpeaksGroupedZoneOnceWithoutBell com.xauusdpro99.voice.ZonePresenceVoiceInstrumentTest
# Deferred; keep the instrumentation method and APK prayer behavior intact.
echo "SKIPPED (deferred): robot-prayer-double-tap"
run_orchestrated premium-robot-voice premiumRobotVoiceEvidence com.xauusdpro99.SixPageUiTest
export_instrumentation_evidence
run_orchestrated stage6-8-notification-atomic atomicNotificationClaimAcrossHelpers com.xauusdpro99.SixPageUiTest
wait_for_stable_framework stage6-8-notification-replay
run_orchestrated stage6-8-notification-replay notificationReplayAfterNewerEventAndReopen com.xauusdpro99.SixPageUiTest
stop_live_evidence_capture
echo "STAGE 4 PASSED: SQLite reopen and offline freshness assertions."
# Separate instrumentation invocations and explicit process termination on disposable CI emulator only.
wait_for_stable_framework stage6
start_live_evidence_capture stage6
if ! run_orchestrated stage6-save saveNotificationSettingsForColdRestart; then
  adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage6-save-logcat.txt || true
  grep -F 'SettingsUiAudit' artifacts/diagnostics/stage6-save-logcat.txt | tail -120 || true
  adb shell uiautomator dump /sdcard/stage6-save.xml || true
  adb pull /sdcard/stage6-save.xml artifacts/diagnostics/ || true
  exit 1
fi
adb exec-out run-as com.xauusdpro99 cat files/notification-restart-audit.txt > artifacts/diagnostics/notification-restart-audit.txt
timeout 30 adb shell am force-stop com.xauusdpro99
test -z "$(adb shell pidof com.xauusdpro99 | tr -d '\r')"
run_orchestrated stage6-reopen verifyNotificationSettingsAfterColdRestart
wait_for_stable_framework stage6-8-notification-process-seed
run_orchestrated stage6-8-notification-process-seed seedNotificationClaimsForProcessRestart
adb exec-out run-as com.xauusdpro99 cat files/notification-claim-restart.txt > artifacts/diagnostics/notification-claim-restart.txt
timeout 30 adb shell am force-stop com.xauusdpro99
test -z "$(adb shell pidof com.xauusdpro99 | tr -d '\r')"
echo "NOTIFICATION CLAIM PROCESS STOP VERIFIED" | tee -a artifacts/diagnostics/notification-claim-restart.txt
wait_for_stable_framework stage6-8-notification-process-recover
run_orchestrated stage6-8-notification-process-recover recoverNotificationClaimsAfterProcessRestart
wait_for_stable_framework stage6-8-notification-tray
run_orchestrated stage6-8-notification-tray concurrentNotificationClaimPostsSingleTrayAlert
wait_for_stable_framework stage6-8-institutional-freshness
run_orchestrated stage6-8-institutional-freshness institutionalDispatchRejectsExpiredAndOldEpoch
wait_for_stable_framework stage6-8-foreground-freshness
run_orchestrated stage6-8-foreground-freshness foregroundDispatchRejectsStaleAndExpiredQuotes
echo "NOTIFICATION CLAIM PROCESS RECOVERY PASSED" | tee -a artifacts/diagnostics/notification-claim-restart.txt
stop_live_evidence_capture
echo "STAGE 6 PASSED: cold process restart notification settings."
# Install a real offline TTS engine only on the disposable CI emulator.
# Pin version and digest; never bundle this APK into the production application.
tts_apk="$(mktemp /tmp/xauusd-espeak-XXXXXX.apk)"
curl --fail --location --retry 3 --connect-timeout 20 --max-time 180 \
  https://f-droid.org/repo/com.reecedunn.espeak_22.apk -o "$tts_apk"
echo "0a7822fec54d7f7ae759ffedc9afeaa77f809587b171fb2101998787821ec790  $tts_apk" | sha256sum -c -
timeout 180 adb install -r "$tts_apk"
rm -f "$tts_apk"
# For this older engine release explicitly run its bundled voice-data installer.
adb shell am start -W -a android.speech.tts.engine.INSTALL_TTS_DATA -p com.reecedunn.espeak | tee artifacts/diagnostics/stage7-voice-install.txt
# Wait for asynchronous extraction / installer activity to finish, retaining evidence.
for attempt in $(seq 1 60); do
  adb shell dumpsys activity activities > artifacts/diagnostics/stage7-installer-activity.txt
  if ! grep -E 'mResumedActivity|topResumedActivity' artifacts/diagnostics/stage7-installer-activity.txt | grep -q 'com.reecedunn.espeak'; then
    break
  fi
  sleep 2
done
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-voice-install-logcat.txt
grep -Ei 'eSpeakTTS|SpeechSynthesis|DownloadVoiceData|Missing base resource|Missing voice data' artifacts/diagnostics/stage7-voice-install-logcat.txt | tail -100 || true
adb shell am force-stop com.reecedunn.espeak
adb shell settings put secure tts_default_synth com.reecedunn.espeak
adb shell settings put secure tts_default_locale com.reecedunn.espeak:id_ID
adb shell am force-stop com.xauusdpro99
{
  adb shell settings get secure tts_default_synth
  adb shell cmd package query-services --brief -a android.intent.action.TTS_SERVICE
  adb shell dumpsys package com.reecedunn.espeak
} > artifacts/diagnostics/stage7-tts-provisioning.txt 2>&1
test "$(adb shell settings get secure tts_default_synth | tr -d '\r')" = com.reecedunn.espeak
wait_for_stable_framework stage7
adb logcat -c
start_live_evidence_capture stage7
run_orchestrated stage7 indonesianVoiceSelectionPersistsAcrossEngines
stop_live_evidence_capture
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-logcat.txt
grep -E 'TTS inventory|Selected voice=|TextToSpeech|eSpeakTTS|SettingsUiAudit' artifacts/diagnostics/stage7-logcat.txt | tail -180 || true
if grep -F 'VOICE_SELECTION_VERIFIED:' artifacts/diagnostics/stage7-logcat.txt; then
  echo "STAGE 7 PASSED: Indonesian voice UI selection and independent engine restoration."
elif grep -F 'VOICE_SELECTION_BLOCKED:' artifacts/diagnostics/stage7-logcat.txt; then
  echo "STAGE 7 BLOCKED: Indonesian voice unavailable; acceptance remains open."
  exit 1
else
  echo "Stage 7 evidence missing"; exit 1
fi
wait_for_stable_framework stage7-cold
if ! run_orchestrated stage7-cold-save saveVoiceForColdRestart; then
  adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-cold-save-logcat.txt || true
  adb shell uiautomator dump /sdcard/stage7-cold-save.xml || true
  adb pull /sdcard/stage7-cold-save.xml artifacts/diagnostics/ || true
  adb exec-out screencap -p > artifacts/diagnostics/stage7-cold-save.png || true
  grep -Ei 'TTS inventory|Selected voice=|SettingsUiAudit|TextToSpeech' artifacts/diagnostics/stage7-cold-save-logcat.txt | tail -150 || true
  exit 1
fi
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-cold-save-logcat.txt
adb exec-out run-as com.xauusdpro99 cat files/voice-restart-audit.properties > artifacts/diagnostics/voice-restart-audit.properties
timeout 30 adb shell am force-stop com.xauusdpro99
test -z "$(adb shell pidof com.xauusdpro99 | tr -d '\r')"
adb logcat -c
if ! run_orchestrated stage7-cold-reopen verifyVoiceAfterColdRestart; then
  adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-cold-logcat.txt || true
  grep -Ei 'TTS inventory|Selected voice=|SettingsUiAudit|TextToSpeech' artifacts/diagnostics/stage7-cold-logcat.txt | tail -150 || true
  exit 1
fi
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-cold-logcat.txt
grep -F 'VOICE_COLD_RESTART_VERIFIED:' artifacts/diagnostics/stage7-cold-logcat.txt
echo "STAGE 7 COLD RESTART PASSED"
wait_for_stable_framework stage7-service
adb logcat -c
if ! run_orchestrated stage7-service activeMonitoringAdoptsVoiceSelection; then
  adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-service-logcat.txt || true
  exit 1
fi
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-service-logcat.txt
grep -F 'VOICE_ACTIVE_SERVICE_VERIFIED:' artifacts/diagnostics/stage7-service-logcat.txt
echo "STAGE 7 ACTIVE SERVICE PASSED"
wait_for_stable_framework stage7-audio
adb logcat -c
if ! run_orchestrated stage7-audio captureIndonesianVoiceAudio; then
  adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-audio-logcat.txt || true
  exit 1
fi
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-audio-logcat.txt
grep -F 'INDONESIAN_AUDIO_CAPTURED:' artifacts/diagnostics/stage7-audio-logcat.txt
adb exec-out run-as com.xauusdpro99 cat files/indonesian-voice-audit.wav > artifacts/diagnostics/indonesian-voice-audit.wav
python3 - <<'PY'
import wave, audioop
with wave.open('artifacts/diagnostics/indonesian-voice-audit.wav','rb') as w:
    frames=w.readframes(w.getnframes())
    assert w.getnframes()/w.getframerate()>0.5, 'Audio too short'
    assert audioop.rms(frames,w.getsampwidth())>0, 'Silent audio'
    print('INDONESIAN_AUDIO_NON_SILENT',w.getframerate(),w.getnframes(),w.getsampwidth())
PY
echo "STAGE 7 AUDIO CAPTURE PASSED; female voice listening review remains open"
wait_for_stable_framework stage7-repeat
adb logcat -c
if ! run_orchestrated stage7-repeat verifyVoiceRepeatSession; then
  adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-repeat-logcat.txt || true
  exit 1
fi
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage7-repeat-logcat.txt
grep -F 'VOICE_REPEAT_SESSION_VERIFIED:' artifacts/diagnostics/stage7-repeat-logcat.txt
echo "STAGE 7 REPEAT SESSION PASSED"
wait_for_stable_framework stage10-offline-publication
adb logcat -c
run_orchestrated stage10-offline-publication offlinePublicationRejectsBothDirections
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage10-offline-publication-logcat.txt
grep -F 'OFFLINE_PUBLICATION_BLOCKED_BUY_CONFIRMED' artifacts/diagnostics/stage10-offline-publication-logcat.txt
grep -F 'OFFLINE_PUBLICATION_BLOCKED_SELL_CONFIRMED' artifacts/diagnostics/stage10-offline-publication-logcat.txt
wait_for_stable_framework stage-endurance-diagnostics
adb logcat -c
run_orchestrated stage-endurance-diagnostics localAuditStartsSamplesAndStopsWithoutFalselyCompleting24Hours com.xauusdpro99.monitoring.AppEnduranceDiagnosticsInstrumentTest
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage-endurance-diagnostics-logcat.txt
grep -F 'LOCAL_ENDURANCE_START_SAMPLE_STOP_VERIFIED' artifacts/diagnostics/stage-endurance-diagnostics-logcat.txt

else
  # A host REST probe is diagnostic only; SignalR acceptance must execute on-device.
  echo "LIVE_ACCEPTANCE_PENDING" | tee artifacts/diagnostics/live-acceptance-status.txt
  python3 .github/scripts/probe-live-provider.py artifacts/diagnostics/provider-before-test.json || true
  live_stage=stage8-network
wait_for_stable_framework stage8-network
start_live_evidence_capture stage8-network
run_orchestrated stage8-network actualNetworkLossAndRecovery
stop_live_evidence_capture
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage8-network-logcat.txt
grep -F 'ACTUAL_NETWORK_LOST_VERIFIED' artifacts/diagnostics/stage8-network-logcat.txt
grep -F 'ACTUAL_NETWORK_RECOVERY_VERIFIED' artifacts/diagnostics/stage8-network-logcat.txt
live_stage=stage9-subscription
wait_for_stable_framework stage9-subscription
start_live_evidence_capture stage9-subscription
run_orchestrated stage9-subscription repeatedConnectDoesNotResubscribe
stop_live_evidence_capture
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage9-subscription-logcat.txt
grep -F 'REPEATED_CONNECT_SINGLE_SUBSCRIPTION_VERIFIED' artifacts/diagnostics/stage9-subscription-logcat.txt
live_stage=stage11-epoch
wait_for_stable_framework stage11-epoch
adb logcat -c
run_orchestrated stage11-epoch recoveredConnectionRejectsOldPublicationEpoch
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage11-epoch-logcat.txt
grep -F 'RECOVERED_OLD_EPOCH_BUY_SELL_BLOCKED_32_CALLS' artifacts/diagnostics/stage11-epoch-logcat.txt
live_stage=stage12-handoff
wait_for_stable_framework stage12-handoff
adb logcat -c
start_live_evidence_capture stage12-handoff
run_orchestrated stage12-handoff exclusiveSignalROwnerHandoff
stop_live_evidence_capture
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage12-handoff-logcat.txt
grep -F 'EXCLUSIVE_SIGNALR_OWNER_HANDOFF_VERIFIED' artifacts/diagnostics/stage12-handoff-logcat.txt
live_stage=stage13-ui-handoff
wait_for_stable_framework stage13-ui-handoff
adb logcat -c
start_live_evidence_capture stage13-ui-handoff
run_orchestrated stage13-ui-handoff monitoringButtonTransfersLiveOwnership
stop_live_evidence_capture
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage13-ui-handoff-logcat.txt
grep -F 'MONITORING_BUTTON_LIVE_HANDOFF_VERIFIED_TWO_CYCLES' artifacts/diagnostics/stage13-ui-handoff-logcat.txt
live_stage=stage14-doze
wait_for_stable_framework stage14-doze
adb logcat -c
start_live_evidence_capture stage14-doze
if ! instrumentation_timeout=900 run_orchestrated stage14-doze forcedDozeMonitoringRecovery; then
  adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage14-doze-logcat.txt || true
  grep -F 'DozeAudit' artifacts/diagnostics/stage14-doze-logcat.txt || true
  exit 1
fi
stop_live_evidence_capture
adb logcat -b all -d -v threadtime > artifacts/diagnostics/stage14-doze-logcat.txt
grep -F 'DOZE_ENTERED' artifacts/diagnostics/stage14-doze-logcat.txt
grep -F 'DOZE_LONG_SAMPLE 10 ' artifacts/diagnostics/stage14-doze-logcat.txt
grep -F 'DOZE_OBSERVED' artifacts/diagnostics/stage14-doze-logcat.txt
grep -F 'DOZE_RECOVERY_VERIFIED' artifacts/diagnostics/stage14-doze-logcat.txt
fi

# SharedPreferences is rewritten by Android; a read during replacement can
# return empty/truncated XML even when the service is healthy. Never freeze
# or evaluate such a sample as evidence of a failed process recovery.
capture_runtime_snapshot() {
  local snapshot="$1"
  adb exec-out run-as com.xauusdpro99 cat shared_prefs/monitoring_runtime.xml > "$snapshot" &&
    python3 - "$snapshot" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
    values = {e.attrib["name"]: e.attrib.get("value", e.text) for e in root}
    assert root.tag == "map" and int(values.get("service_started_at", 0)) > 0
except (ET.ParseError, OSError, KeyError, ValueError, AssertionError):
    sys.exit(1)
PY
}

# Actual OS reboot, outside instrumentation so the runner cannot mask boot behavior.
wait_for_stable_framework stage15-preboot
adb exec-out run-as com.xauusdpro99 cat /proc/sys/kernel/random/boot_id > artifacts/diagnostics/stage15-boot-before.txt
# Preserve application settings; corroborate persisted status with new boot broadcast history.
adb shell am start -W -n com.xauusdpro99/.MainActivity
adb shell input keyevent KEYCODE_HOME
timeout 30 adb reboot
timeout 180 adb wait-for-device
wait_for_stable_framework stage15-postboot
adb exec-out run-as com.xauusdpro99 cat /proc/sys/kernel/random/boot_id > artifacts/diagnostics/stage15-boot-after.txt
test -s artifacts/diagnostics/stage15-boot-after.txt
if cmp -s artifacts/diagnostics/stage15-boot-before.txt artifacts/diagnostics/stage15-boot-after.txt; then
  echo "Kernel boot identity unchanged"; exit 1
fi
# Verify actual boot broadcast delivery in Android's retained broadcast history,
# plus the receiver's documented persisted status before opening the activity.
for attempt in $(seq 1 30); do
  adb shell dumpsys activity broadcasts > artifacts/diagnostics/stage15-broadcasts.txt
  adb exec-out run-as com.xauusdpro99 cat shared_prefs/monitoring_runtime.xml > artifacts/diagnostics/stage15-runtime-before-open.xml || true
  if grep -F 'DEVICE RESTARTED' artifacts/diagnostics/stage15-runtime-before-open.xml && grep -F 'MonitoringBootReceiver' artifacts/diagnostics/stage15-broadcasts.txt; then break; fi
  sleep 2
done
grep -F 'DEVICE RESTARTED' artifacts/diagnostics/stage15-runtime-before-open.xml
grep -F 'MonitoringBootReceiver' artifacts/diagnostics/stage15-broadcasts.txt
adb shell dumpsys activity services com.xauusdpro99 > artifacts/diagnostics/stage15-services-before-open.txt
echo "ACTUAL_REBOOT_RECEIVER_VERIFIED; automatic foreground service startup not asserted"
if [[ "$scope" == "actual-live" ]]; then
  live_stage=postboot
  # No activity or instrumentation may start between reboot and this assertion.
  for attempt in $(seq 1 60); do
    if ! capture_runtime_snapshot artifacts/diagnostics/stage15-auto-runtime.xml; then
      echo "STAGE15_RUNTIME_XML_RETRY attempt=$attempt"
      sleep 2
      continue
    fi
    adb shell dumpsys activity services com.xauusdpro99 > artifacts/diagnostics/stage15-auto-services.txt
    now=$(adb shell date +%s | tr -d '\r')
    if python3 - "$now" <<'PY'
import sys, xml.etree.ElementTree as ET
p={e.attrib["name"]: e.attrib.get("value",e.text) for e in ET.parse("artifacts/diagnostics/stage15-auto-runtime.xml").getroot()}
now=int(sys.argv[1])*1000+999
boot=int(p.get("boot_received_at",0))
start=int(p.get("service_started_at",0))
heartbeat=int(p.get("service_heartbeat_at",0))
tick=int(p.get("last_tick_at",0))
assert 0 < boot <= start <= heartbeat <= now
assert start <= tick <= now and now-tick <= 15000
assert p.get("service_running")=="true" and p.get("connection_status")=="LIVE"
assert "MarketMonitoringService" in open("artifacts/diagnostics/stage15-auto-services.txt").read()
print("POSTBOOT_AUTO_FRESH_LIVE_VERIFIED",boot,start,heartbeat,tick)
PY
    then
      echo "POSTBOOT_AUTO_FRESH_LIVE_VERIFIED" | tee artifacts/diagnostics/stage15-live-status.txt
      break
    fi
    sleep 2
  done
  grep -Fx 'POSTBOOT_AUTO_FRESH_LIVE_VERIFIED' artifacts/diagnostics/stage15-live-status.txt
else
  echo "POSTBOOT_LIVE_NOT_IN_OFFLINE_SCOPE" | tee artifacts/diagnostics/stage15-live-status.txt
fi

# Independent abrupt process-death gate, after automatic live recovery.
# Do not force-stop: that is an explicit user stop and blocks sticky restart.
if [[ "$scope" == "actual-live" ]]; then
  live_stage=process-death
  old_pid=$(adb shell pidof com.xauusdpro99 | tr -d '\r')
  [[ "$old_pid" =~ ^[0-9]+$ ]]
  captured=false
  for attempt in $(seq 1 10); do
    if capture_runtime_snapshot artifacts/diagnostics/stage17-before.xml; then
      captured=true
      break
    fi
    echo "STAGE17_BASELINE_XML_RETRY attempt=$attempt"
    sleep 1
  done
  if [ "$captured" != true ]; then
    echo "STAGE17_BASELINE_XML_CAPTURE_FAILED"
    exit 1
  fi
  # Confirm the baseline belongs to the process we are about to kill.
  [[ "$(adb shell pidof com.xauusdpro99 | tr -d '\r')" == "$old_pid" ]]
  adb shell dumpsys activity services com.xauusdpro99 > artifacts/diagnostics/stage17-before-services.txt
  grep -E 'ServiceRecord.*MarketMonitoringService' artifacts/diagnostics/stage17-before-services.txt
  kill_at=$(adb shell date +%s | tr -d '\r')
  echo "$old_pid $kill_at" > artifacts/diagnostics/stage17-kill.txt
  adb shell run-as com.xauusdpro99 kill -9 "$old_pid"
  for attempt in $(seq 1 90); do
    new_pid=$(adb shell pidof com.xauusdpro99 | tr -d '\r' || true)
    if [[ "$new_pid" =~ ^[0-9]+$ ]] && [[ "$new_pid" != "$old_pid" ]]; then
      if ! capture_runtime_snapshot artifacts/diagnostics/stage17-after.xml; then
        echo "STAGE17_RECOVERY_XML_RETRY attempt=$attempt"
        sleep 2
        continue
      fi
      adb shell dumpsys activity services com.xauusdpro99 > artifacts/diagnostics/stage17-after-services.txt
      now=$(adb shell date +%s | tr -d '\r')
      if python3 - "$kill_at" "$now" "$old_pid" "$new_pid" <<'PY'
import sys, re, xml.etree.ElementTree as ET
def prefs(name):
    return {e.attrib["name"]:e.attrib.get("value",e.text) for e in ET.parse("artifacts/diagnostics/stage17-"+name+".xml").getroot()}
before, after = prefs("before"), prefs("after")
kill_at, now = int(sys.argv[1])*1000, int(sys.argv[2])*1000+999
start, heartbeat, tick = (int(after.get(k,0)) for k in ("service_started_at","service_heartbeat_at","last_tick_at"))
checks = {
    "new_service_start": start > int(before["service_started_at"]) and kill_at <= start <= heartbeat <= now,
    "fresh_tick": start <= tick <= now and now-tick <= 15000,
    "running_live": after.get("service_running")=="true" and after.get("connection_status")=="LIVE",
    "android_service_record": bool(re.search(r"ServiceRecord.*MarketMonitoringService",open("artifacts/diagnostics/stage17-after-services.txt").read())),
}
pending = [name for name, passed in checks.items() if not passed]
if pending:
    print("PROCESS_DEATH_PENDING", ",".join(pending), "start", start, "heartbeat", heartbeat, "tick", tick, "now", now, "connection", after.get("connection_status"))
    sys.exit(1)
print("PROCESS_DEATH_FRESH_LIVE_VERIFIED",sys.argv[3],sys.argv[4],start,heartbeat,tick)
PY
      then
        echo "PROCESS_DEATH_FRESH_LIVE_VERIFIED" | tee artifacts/diagnostics/stage17-status.txt
        break
      fi
    fi
    sleep 2
  done
  grep -Fx 'PROCESS_DEATH_FRESH_LIVE_VERIFIED' artifacts/diagnostics/stage17-status.txt
  echo "LIVE_GATES_VERIFIED" | tee artifacts/diagnostics/live-gates-status.txt
  echo "LIVE_ACCEPTANCE_VERIFIED: actual fresh quote, network transitions, subscription, publication epoch, ownership, Doze, OS reboot and process death." | tee artifacts/diagnostics/live-acceptance-status.txt
  exit 0
fi

# Legacy disabled preference migration: always-on monitoring must restore after reboot.
run_orchestrated stage16-disable-before-boot disableMonitoringBeforeReboot
adb shell dumpsys activity services com.xauusdpro99 > artifacts/diagnostics/stage16-services-before.txt
if grep -E "ServiceRecord.*MarketMonitoringService" artifacts/diagnostics/stage16-services-before.txt; then
  echo "Android still has monitoring service before disabled reboot"; exit 1
fi
adb exec-out run-as com.xauusdpro99 cat shared_prefs/monitoring_settings.xml > artifacts/diagnostics/stage16-settings-before.xml
adb exec-out run-as com.xauusdpro99 cat /proc/sys/kernel/random/boot_id > artifacts/diagnostics/stage16-boot-before.txt
timeout 30 adb reboot
timeout 180 adb wait-for-device
wait_for_stable_framework stage16-migration-postboot
adb exec-out run-as com.xauusdpro99 cat /proc/sys/kernel/random/boot_id > artifacts/diagnostics/stage16-boot-after.txt
test -s artifacts/diagnostics/stage16-boot-after.txt
! cmp -s artifacts/diagnostics/stage16-boot-before.txt artifacts/diagnostics/stage16-boot-after.txt || exit 1
for attempt in $(seq 1 30); do
  adb exec-out run-as com.xauusdpro99 cat shared_prefs/monitoring_runtime.xml > artifacts/diagnostics/stage16-runtime.xml || true
  if grep -F 'DEVICE RESTARTED — restore requested' artifacts/diagnostics/stage16-runtime.xml && grep -E 'name="service_running" value="true"' artifacts/diagnostics/stage16-runtime.xml; then break; fi
  sleep 2
done
grep -F 'DEVICE RESTARTED — restore requested' artifacts/diagnostics/stage16-runtime.xml
for sample in $(seq 1 6); do
  # SharedPreferences may be replaced while the service writes. Require a
  # complete XML snapshot before evaluating the unchanged migration assertions.
  for kind in runtime settings; do
    snapshot="artifacts/diagnostics/stage16-$kind-$sample.xml"
    captured=false
    for attempt in 1 2 3 4 5; do
      if adb exec-out run-as com.xauusdpro99 cat "shared_prefs/monitoring_$kind.xml" > "$snapshot" &&
         python3 -c 'import sys, xml.etree.ElementTree as E; assert E.parse(sys.argv[1]).getroot().tag == "map"' "$snapshot"; then
        captured=true
        break
      fi
      echo "STAGE16_XML_CAPTURE_RETRY kind=$kind sample=$sample attempt=$attempt"
      sleep 1
    done
    if [ "$captured" != true ]; then
      echo "STAGE16_XML_CAPTURE_FAILED kind=$kind sample=$sample"
      exit 1
    fi
  done
  adb shell dumpsys activity services com.xauusdpro99 > "artifacts/diagnostics/stage16-services-$sample.txt"
  python3 - "$sample" <<'PY'
import sys, xml.etree.ElementTree as ET
n=sys.argv[1]
def prefs(name):
    return {e.attrib["name"]:e.attrib.get("value",e.text) for e in ET.parse(f"artifacts/diagnostics/stage16-{name}-{n}.xml").getroot()}
p=prefs("runtime")
assert prefs("settings").get("background_monitor_enabled")=="true"
assert p.get("service_running")=="true"
assert p.get("boot_status")=="DEVICE RESTARTED — restore requested"
assert int(p.get("service_started_at",0)) >= int(p["boot_received_at"])
assert any("ServiceRecord" in line and "MarketMonitoringService" in line for line in open(f"artifacts/diagnostics/stage16-services-{n}.txt"))
PY
  sleep 5
done
echo "POSTBOOT_LEGACY_DISABLED_MIGRATION_VERIFIED" | tee artifacts/diagnostics/stage16-disabled-status.txt
echo "OFFLINE_MAIN_SCOPE_PASSED; market-dependent acceptance belongs to the independent jobs and is not verified here." | tee artifacts/diagnostics/main-scope-status.txt

