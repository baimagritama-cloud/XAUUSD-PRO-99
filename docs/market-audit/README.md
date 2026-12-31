# Independent real-market audit harness (host JVM)
Read-only research outside the APK. No Android database, voice, signals or trading. The production source revision is pinned by the caller. Current verified revision 0dedeaecc543cc0d7d5e6d405e722af33618aa40. Keep M3 unchanged; no promotion based on isolated or retrospective outcomes.

Run `python3 docs/market-audit/prepare.py /path/to/checkout /path/to/empty/audit-work`. Compile in audit-work:
```sh
javac --release 17 -d classes $(find src -name '*.java')
# or ECJ: java -jar ecj.jar -17 -proc:none -d classes $(find src -name '*.java')
bash capture.sh
```
capture.sh fetches native BiQuote OHLC and quote with actual receipt timestamps, validates freshness and executes the production pure-Java core, with actual issue time before settlement. Outputs precise M1 / M5 multi-horizon / NEXT_CLOSE and research-only AUDIT_NEXT_CLOSE locks. Missing/invalid data and MIXED are not directional decisions. Capture near the start of the relevant native interval for next-close. Freeze output before settlement; afterward compare only closed, contiguous same-source native candles at the specified horizon. M1 compare issue mid to minute close (not candle open), other next-close body per production doji rule (<=10% range), M5 compare anchor close to end close with 0.02 neutral band. M2/M3 aggregate native M1; H8/H12 aggregate H4; W1 withheld. No claim of the phone's original locked forecast.
 
FreshReplay.java can perform a retrospective replay from a local `bars.tsv` of native closed rows ordered as timeframe, epoch millisecond open, open, high, low, close, volume, tick volume. Set CAP to capture epoch seconds and AUDIT_SINCE ISO UTC cutoff; run `java -cp classes com.xauusdpro99.data.prediction.FreshReplay`. Passing 'all' includes old outcomes too. Replay uses simulated receipt at each origin, actual M1 next open as historical opening quote proxy, per-horizon non-overlapping direction denominators, D1 actual open timing proxy; not a forward audit. Keep prospective vs retrospective separated. Do not upload raw third-party history into repo.

## Two-way path research
Capture a fresh authenticated/public provider SignalR subscription with the optional Python websockets module installed: `python3 capture_ticks.py`. Set CAPTURE_SECONDS and TICKS_FILE if necessary. Capture begins before the candidate frame opens. The script records only actual received source timestamps and explicit mid fields, preserves competing prices at the same source timestamp, and stops on a stream gap. No OHLC-derived order.

Prepare latest native OHLC TSV with real capture receipts (same format as capture.sh). Run PathLiveStart with the path to the active observed tick TSV. It runs the same existing V2 selector and actual zones/ATR, attempts a prospective lock within the original 30 second window, then, only if a plan is locked, observes actual subsequent tape until horizon and evaluates with the existing Tracker. Missing or conflicting evidence is not inferred. An absent lock is coverage evidence only, not a loss/win. Do not change production rules from this standalone host research. Store only summarized findings, never raw source data in repo.
