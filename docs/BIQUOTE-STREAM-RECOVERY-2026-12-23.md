# BiQuote stream recovery — 23 Dec 2026, 07:48 WIB

Phone audit: user reports repeated STALE / RECONNECTING in verified build #1036. Screenshot at 07:46 WIB shows STALE and blocked M1 prediction, not a confirmed provider or phone network cause. No device log was supplied.

Code findings:
- The old 30-second stream-silence watchdog used last **fresh** ReceiveTick, so valid but stale incoming provider messages could be mistaken for a dead transport. It also competed with the in-flight stale recovery probe.
- Intentional hub stops could trigger the normal onClosed reconnect path. Older connections could create redundant pending requests. Successful start reset reconnect backoff before a fresh quote arrived.
- Service notifications were often updated twice on every fresh tick and could label a timestamp-rejected tick as LIVE based on its payload alone, independently of the validated connection status.

Changes:
- Track last valid stream message separately from last fresh stream tick. Probe stale data on the existing subscription with monotonic rate limits and backoff; reconnect for actual silence once the bounded probe is no longer running. No second active connection or synthetic/old quote accepted. Ignore deliberate stop callbacks, coalesce scheduled reconnect, reset connection backoff only on independently validated fresh quote.
- Keep the established 15s freshness limit, provider age/source timestamp validation, stale/missing-data blocking and actual LIVE indicator. Service notification follows validated connection and receive age, avoids duplicate unchanged LIVE status processing. Actual connection reason available via tap quote details, while header display unchanged.
- New StreamRecoveryPolicyTest covers stale-but-arriving messages vs silence, bounded recheck, provider closure, missing baseline and in-flight probe. Existing network loss/restoration, repeated subscription, DOZE, reboot, and process-death integration tests unchanged.

No local Android SDK/Java compiler available in cloud; CI and physical-device continuous comparison pending. This is a repair of verified code failure modes, not confirmation of the exact source of phone connection instability or a guarantee against provider/network outages.
