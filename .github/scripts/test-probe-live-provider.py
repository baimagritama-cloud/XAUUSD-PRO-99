#!/usr/bin/env python3
"""Exercise the diagnostic and ensure independent CI scope boundaries remain explicit."""
import datetime as dt
import importlib.util
import json
import pathlib
import re
import unittest

HERE = pathlib.Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("probe_live_provider", HERE / "probe-live-provider.py")
probe = importlib.util.module_from_spec(spec)
spec.loader.exec_module(probe)


class ProbeTest(unittest.TestCase):
    def setUp(self):
        self.now = 1798250400000
        self.payload = {"symbol": "XAUUSD", "mid": 3600.1, "bid": 3600, "ask": 3600.2,
                        "timestamp": self.ts(self.now), "marketState": "open", "stale": False,
                        "quoteAgeSeconds": 0}

    def ts(self, n):
        return dt.datetime.fromtimestamp(n / 1000, tz=dt.timezone.utc).isoformat()

    def classify(self, code=200, **changes):
        payload = dict(self.payload, **changes)
        return probe.classify_payload(code, json.dumps(payload).encode(), self.now)

    def test_missing_tick_not_market_closed(self):
        self.assertEqual("NO_TICK", probe.classify_payload(404, b'{"message":"No tick data available for \'XAUUSD\'"}', self.now))
        self.assertEqual("HTTP_ERROR", probe.classify_payload(404, b"not found", self.now))
        self.assertEqual("CLOSED_REPORTED", self.classify(marketState="closed"))

    def test_timestamp_missing_stale_and_boundary(self):
        self.assertEqual("FRESH_REST_QUOTE", self.classify())
        self.assertEqual("FRESH_REST_QUOTE", self.classify(timestamp=self.ts(self.now-15000)))
        self.assertEqual("STALE_QUOTE", self.classify(timestamp=self.ts(self.now-15001)))
        self.assertEqual("STALE_QUOTE", self.classify(timestamp=None))
        self.assertEqual("FRESH_REST_QUOTE", self.classify(timestamp=None, time=self.ts(self.now)))
        self.assertEqual("STALE_QUOTE", self.classify(timestamp="2026-12-26"))

    def test_timestamp_skew_requires_corroboration(self):
        self.assertEqual("FRESH_REST_QUOTE", self.classify(timestamp=self.ts(self.now+2000), quoteAgeSeconds=None))
        self.assertEqual("STALE_QUOTE", self.classify(timestamp=self.ts(self.now+2001), quoteAgeSeconds=None))
        self.assertEqual("FRESH_REST_QUOTE", self.classify(timestamp=self.ts(self.now+10000)))
        self.assertEqual("STALE_QUOTE", self.classify(timestamp=self.ts(self.now+10001)))

    def test_reject_invalid_values(self):
        for change in ({"symbol":"EURUSD"}, {"mid":0}, {"bid":-1}, {"ask":True}, {"mid":float("inf")}):
            self.assertEqual("INVALID_PAYLOAD", self.classify(**change))
        for change in ({"stale":True}, {"quoteAgeSeconds":16}, {"quoteAgeSeconds":-1}, {"quoteAgeSeconds":float("nan")}):
            self.assertEqual("STALE_QUOTE", self.classify(**change))

    def test_failure_annotation_never_qualifies_pass(self):
        self.assertIn("REST_UNAVAILABLE_UNVERIFIED", probe.baseline_failure("NO_TICK", "NO_TICK"))
        for before, after in (("NO_TICK", "FRESH_REST_QUOTE"), ("UNKNOWN", "NO_TICK"), ("INVALID_PAYLOAD", "NO_TICK")):
            status = probe.baseline_failure(before, after)
            self.assertIn("FAILED_UNVERIFIED", status)
            self.assertNotIn("REST_UNAVAILABLE", status)


class ScopeTest(unittest.TestCase):
    def test_scopes_and_required_calls(self):
        script = (HERE / "run-emulator-ui-tests.sh").read_text()
        workflow = (HERE.parent / "workflows" / "android-emulator-ui.yml").read_text()
        self.assertIn("scope: [offline-main, provider-history, actual-live, candidate-history, premium-resolution]", workflow)
        self.assertIn("fail-fast: false", workflow)
        self.assertNotIn("continue-on-error", workflow)
        self.assertNotIn("weekend_deferred", script)
        offline, live = script.split('if [[ "$scope" == "offline-main" ]]; then\n', 1)[1].split('# A host REST probe', 1)
        for method in ("actualNetworkLossAndRecovery", "repeatedConnectDoesNotResubscribe",
                       "recoveredConnectionRejectsOldPublicationEpoch", "exclusiveSignalROwnerHandoff",
                       "monitoringButtonTransfersLiveOwnership", "forcedDozeMonitoringRecovery"):
            self.assertNotIn(method, offline)
            self.assertEqual(1, live.count(method))
        self.assertNotIn("auditActualHistory", offline)
        self.assertIn("offlinePublicationRejectsBothDirections", offline)
        self.assertLess(live.index("POSTBOOT_AUTO_FRESH_LIVE_VERIFIED"), live.index("PROCESS_DEATH_FRESH_LIVE_VERIFIED"))
        self.assertLess(live.index("grep -Fx 'PROCESS_DEATH_FRESH_LIVE_VERIFIED'"), live.index('echo "LIVE_GATES_VERIFIED"'))
        self.assertIn("LIVE_BASELINE_FAILED_UNVERIFIED", probe.baseline_failure("UNKNOWN", "UNKNOWN"))
        self.assertIn("exit \"$exit_code\"", script)


if __name__ == "__main__":
    unittest.main(verbosity=2)
