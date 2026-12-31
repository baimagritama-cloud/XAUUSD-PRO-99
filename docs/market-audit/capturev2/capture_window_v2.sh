#!/bin/bash
# Research host capture only; never alter Android production. One bounded retry
# of missing REST endpoints. Exact origin window required for actual paired score.
set -u
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
scope=${1:?M3 or M5 or BOTH}
origin=${2:?UTC epoch seconds aligned}
case "$scope" in M3) step=180;; M5) step=300;; BOTH) step=900;; *) exit 2;; esac
if ((origin % step != 0)); then echo "unaligned origin" >&2; exit 2; fi
tag=$(date -u -d "@$origin" +%Y%m%d_%H%M)
work="$ROOT/freshlock/$tag"
mkdir "$work" || { echo "Origin already captured; never overwrite receipt" >&2; exit 2; }
cd "$work" || exit 2
ln -sfn "$ROOT/audit1231/verified/classes" classes
ln -sfn "$ROOT/capturev2/classes" capture_classes
case "$scope" in M3) intervals=(1m 1h 4h 1d);; M5) intervals=(1m 5m 1h 4h 1d);; BOTH) intervals=(1m 5m 15m 30m 1h 4h 1d);; esac
delay=$(python - "$origin" <<'PY'
import sys,time
print(max(0,int(sys.argv[1])+1-time.time()))
PY
)
sleep "$delay"
within(){ local n; n=$(date -u +%s); ((n>=origin && n-origin<30)); }
if ! within; then echo "Late before capture" >&2; exit 3; fi
mkdir -p prospective
rm -f prospective/*.json prospective/*.received
for retry in 1 2; do
 for i in "${intervals[@]}"; do
  if ! test -s "prospective/$i.received"; then
    (curl -fsS --max-time 7 "https://biquote.io/api/XAUUSD/ohlc?interval=$i&limit=1000" -o "prospective/$i.json" && date -u +%s%3N > "prospective/$i.received")&
  fi
 done
 wait
 within || { echo "Late before complete receipt" >&2; exit 3; }
 complete=1
 for i in "${intervals[@]}"; do test -s "prospective/$i.received" || complete=0; done
 ((complete)) && break
done
for i in 1h 4h 1d; do test -s "prospective/$i.received" || { echo "Required source context incomplete, no claim" >&2; exit 4; }; done
# Optional missing unrelated frame is explicitly withheld, not imputed. Require at least one requested base.
if ! test -s prospective/1m.received && ! test -s prospective/5m.received && ! test -s prospective/15m.received && ! test -s prospective/30m.received; then echo "No timely short frame source" >&2; exit 4; fi
curl -fsS --max-time 5 'https://biquote.io/api/XAUUSD?allowStale=false' -o prospective/quote.json || exit 4
date -u +%s%3N > prospective/quote.received
within || exit 3
bash "$ROOT/capturev2/finalize-fast.sh" > incumbent.log || exit 5
within || { echo "Late incumbent result; no paired score" >&2; exit 3; }
if [[ "$scope" == M3 || "$scope" == BOTH ]]; then
 (cd "$ROOT/m3open1231" && python issue_m3_open_shadow.py "$work/prospective" "$work/incumbent.log") > m3_shadow.json 2>m3_shadow.err
fi
if [[ "$scope" == M5 || "$scope" == BOTH ]]; then
 if test -d "$ROOT/analog1231/classes"; then
   java -cp "$ROOT/analog1231/classes:classes" com.xauusdpro99.data.prediction.M5AnalogLiveShadow > m5_analog_shadow.log 2>m5_analog_shadow.err || { rm -f m5_analog_shadow.log; echo " Analog shadow withheld: timing/provenance check" >> m5_analog_shadow.err; }
 fi
 (cd "$ROOT/transfer1231" && python issue_shadow.py "$work/prospective") > m5_binary.log 2>m5_binary.err
 (cd "$ROOT/reversal1231" && python issue_reversal_shadow.py "$work/prospective" "$work/incumbent.log") > m5_reversal.json 2>m5_reversal.err
fi
cat incumbent.log
for f in m3_shadow.json m3_shadow.err m5_binary.log m5_binary.err m5_reversal.json m5_reversal.err m5_analog_shadow.log m5_analog_shadow.err; do [[ ! -f "$f" ]] || cat "$f"; done
