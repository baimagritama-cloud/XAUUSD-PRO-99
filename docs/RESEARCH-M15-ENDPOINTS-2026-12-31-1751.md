# Forward audit 31 Dec 17:27 WIB
Host-only native receipt research, no production app change.
 
10:10 frozen M5 opening bullish10 and15 were both incorrect: actual
closes3554.404 and3555.090 vs prior close3562.276, native receipt
10:27:24.122; 30m expiry10:40 pending. Independent opening totals
10m3/8,15m4/8,30m5/5. Quote fade same bullish prediction wrong;
independent now3/4 vs opening3/4. No incremental gain.
 
10:15 overlapping M5 10m base and quote fade bullish wrong vs old
bearish correct (actual3555.090 vs3558.968). Diagnostic, not independent
since overlaps10:10–10:20. Old directional M5 5m and10m prior-close
endpoint both bearish correct; 15/30 endpoints pending10:30/45.
Candle-body and endpoint measures remain separate.
 
Next full aligned 10:30 will settle first M15 candidate and attempt new
M30/M15 specialists. Pending 10:10 M5 30 at10:40. 

10:30 aligned full source failed (transient HTTP503, required D1/5m missing
within bounded attempts); no issuance. Fresh M5/15 native receipts at
10:30:40.817/.576 settle existing 10:15 first M15 specialist: 
O3558.818 H3559.194 L3550.422 C3550.939, bearish actual, incumbent
bearish correct and new bullish wrong. Candidate0/1 vs old1/1. Full
three native M5 aggregate matches native M15 exactly. Old M5
15m endpoint bearish correct; frozen 10:15 base bullish wrong on overlap.
 
NEW host-only full-capture transport experiment: stagger requests .22s,
same maximum two attempts, second retry at origin+14s, record HTTP code,
return code, measured duration and actual receipt. No changes to existing
30s issue or quote freshness limit, no source substitution or production
code. v4 only used for BOTH (full), v2 still focus. Bash syntax PASS.
capturev4/capture_window_v4.sh SHA69ed9ccfed7ded8e28491b39066edc8539ba70fe414804ac426335b9b8011180;
capturev4/lock_research_window.sh SHA5809e107e28b7af80f371bcfa2182e25742c0191b6985c0cafbab0945e97ac2c.
First new attempt10:45. No assertion of improved provider availability yet.

10:33 recovery focused capture valid. M3 incumbent BEARISH, both frozen
opening and follow benchmarks BULLISH, exact open3550.886 quote3550.919,
candidate issued10:33:10.087 and follow10:33:10.192, expiry10:36.
This is a paired directional comparison with actual production rule, not
the many previous MIXED cases. M1 unconfirmed, no correction lock.
 
10:34 new M15 duration benchmark prepared before next aligned lock:
if exact native incumbent M15 emits direction, freeze same direction
at previous native M15 close and separately test endpoints30/45/90.
Prior retrospective same-direction evidence30m36/58,45m28/41,90m15/22
was not prospective; prior analog reversal candidate did not improve.
Require initial exact native partial opening and prior OHLC, complete
contiguous native 15m closed endpoints, .02 threshold, strict actual
receipt, no backfill. Overlapping windows per horizon excluded.
Two synthetic fixture tests pass (correct and pending, gap withheld).
Issue SHAaa6af92d9186a215bc5e2cffe7d3719dfa34c55c0b3d1d1443c20fb8b720bcbf,
settle26fa330bb5d59b779b1d07a2d8469388fcb7cab3a225569bb37040b6f41b6aa5.
No new UI, production or risk gate change. First valid future opportunity
10:45 if native incumbent is directional.

10:33 native M3 result O3550.886 H3552.124 L3549.880 C3549.880
(receipt10:36:12.035) bearish. Both candidates bullish wrong, original
incumbent bearish correct. Opening15/34, paired6/12 vs3/12;
follow1/3 vs base0/3; paired incumbent comparison0/1 vs1/1.
10:36 new M1 both bearish exact issue-mid3550.079 expires10:37, M2
original specialist bullish, fade bearish same as incumbent, expiry10:38,
M3 opening and follow bullish vs incumbent bearish expiry10:39.
Strict valid native locks. Pending.

10:36 outcomes from native receipt10:40:05.156: M1 both bearish wrong
actual3550.396 vs issue3550.079; new paired5/8 vs old3/8. M2 specialist
bullish correct, new fade and incumbent bearish incorrect, actual
O3550.043 H3551.524 L3549.507 C3550.919; fade2/5 vs base1/5, specialist
1/9. M3 both bullish correct vs old bearish wrong, O3550.043 H3551.524
L3549.507 C3551.032. Opening16/35, paired7/13 vs3/13; follow2/4
vs base1/4, paired incumbent1/2 vs1/2.
 
10:10 M5 30m bullish wrong actual3550.781 vs3562.276,
native receipt10:40:06.125. Independent30m5/6 (83.3%, small sample);
10m3/8,15m4/8. First independent failure, not perfect. 
10:40 new M5 observed opening3550.827, previous close anchor3550.781,
quote3551.611, all frozen opening horizons bullish vs original incumbent
bearish, exact issue10:40:10.314, expiries10:50/55/11:10; nonoverlap
all three. M5 10m quote fade bearish matches incumbent, swing retest
candidate bullish (reversal), native binary abstained. M2 specialist bullish
vs fade and incumbent bearish, expires10:42. M1 unconfirmed.

Reliability check: independent M5 30m5/6 has Wilson95%43.65–96.99%;
mean actual frozen model selected-class score52.999%, event Brier0.22833.
The 10:10 incorrect selected bullish score51.998%, not a high-confidence
forecast. Observed 83.3% sample hit rate is not next-prediction probability.
M1 5/8 Wilson95%30.57–86.32%; M3 16/35 Wilson95%30.47–61.81%.
Do not alter reported model probabilities or gate thresholds based on
these small/reused samples.

10:42 focused quote request timed out (HTTP connection timeout after5s),
so no new prediction; its valid native1m receipt still settled10:40 M2
O3550.827 H3552.163 L3550.383 C3551.389 bullish, receipt10:42:07.073.
Original specialist bullish correct; fade/old bearish wrong. Fade2/6
vs base2/6, paired old0/2 vs fade0/2; original specialist2/10.
No correction gain proven.

10:45 staggered full-capture transport experiment recovered all7 native
intervals; six HTTP200 complete on first attempt, 15m HTTP200 timed out
at6020ms (rc28), second attempt complete2502ms; exact incumbent issue
10:45:19.980, emitted10:45:20.276, source10:45:18. All within limits.
One successful quarter-hour window does not prove transport improvement at
whole-hour boundaries; retained as host-only bounded retry experiment.
 
M15 specialist score below threshold, both candidate and incumbent MIXED,
so no directional issuance or new M15 longer horizon (requires directional
incumbent; deliberate no-scoring). M3 incumbent/opening/follow all bearish,
native open3553.227, expiry10:48. M1 unconfirmed.
M5 10:45 overlapping diagnostic base/incumbent all bearish,
anchor3553.335, quote3552.902; quote-fade 10m bullish against both.
Endpoints10:55/11:00/11:15 overlap 10:40 independent windows,
do not double-count. 
10:15 old M5 30 endpoint bearish correct actual3553.335 vs3558.968
at10:45 receipt; base also bearish correct on overlap, 10/15 old bearish
correct and base bullish wrong. These separate old directional cases
are not independent opening-candidate statistics.

Updated native retrospective as of10:45: unique rows
M1 883,M5 405,M15 231,M30 211,H1 177,H4 182,D1 499; zero conflicts.
Chronological actual-native replay M1 172/377,M2 50/118,M3 53/122,
M5 100/208,M15 57/117,M30 47/102,H1 26/54,H4 16/42,H8 5/11,H12 2/2,
D1 99/199; W1 withheld. M5 endpoints10m64/117,15m47/82,30m25/47.
M15 endpoints30/45/90 =38/63,29/45,16/25. Native replay cohort shifts
with source availability and rolling capacity; not forward probability.
 
Future host orchestration includes M15 horizon helper and nonoverlap aggregate
m15horizon1734/summarize_m15_horizons.py SHAce30338909689dd1164990916d30c29f5ff61ea3135b91c0b4e9a8f9a1994556.
Wrapper SHA20e52be8b47ba61ae6eda2f738a4d1877d06f9276fd31fb5a51447d0595af20e,
settlement SHA9a202c239cdd5d80973fb1ff4aa39eaea32e1da033ea0d2200f99847b640a440.
Bash syntax/Python compile pass. No M15 horizon directional lock yet.

10:45 M3 all bearish wrong, native O3553.227 H3555.380
L3552.876 C3554.075, receipt10:48:05.375. Opening16/36, paired
7/14 vs3/14; follow2/5 vs base1/5, paired incumbent1/3 vs1/3.
10:48 M3 both candidates and incumbent bearish, expires10:51;
M2 both candidate and fade bullish vs incumbent bearish, expires10:50.
M1 unconfirmed; no score until native maturity.

10:50 focused attempted but required native context timed out; no new
issuance. Fresh 1m and5m at 10:50:40.737/.819 settle existing:
10:40 independent M5 10m BULLISH base correct vs bearish old and
bearish fade wrong (actual3552.727 vs3550.781). Independent opening now
4/9, 15m4/8,30m5/6, quote fade3/5 vs base4/5. This is an actual
paired directional comparison; no incremental gain for quote-fade.
10:48 M2 both bullish candidates wrong vs bearish old correct: native
O3553.814 H3553.858 L3552.451 C3552.727. Fade2/7 vs base2/7,
paired0/3 vs old1/3. New M3 10:48 outcome still pending at this receipt
because 10:51 expiry has not occurred.

10:48 M3 all bearish correct O3553.814 H3553.858 L3552.246 C3552.811
native receipt10:51:06.417. Original opening17/37, paired8/15 vs
incumbent4/15. Follow3/6 vs base2/6, incumbent paired2/4 vs2/4.
No new production fit. M2 original2/11 paired2/5 vs2/5; correction2/7
vs base2/7, old paired1/3 vs fade0/3, no qualify. 
Independent M5 10m4/9,15m4/8,30m5/6. Quote fade3/5 vs base4/5,
incumbent paired0/1 both fade and old. 10:40 15m/30m pending10:55/11:10,
10:45 overlap diagnostics pending10:55/11:00/11:15. No new M1 after10:36
settled (5/8 vs old3/8). M15 candidate0/1 vs old1/1, one MIXED
candidate coverage; no directional horizon lock. 
No executable changes, no promotion.

## capturev4/capture_window_v4.sh
```
#!/bin/bash
# Host-only staggered native request experiment; unchanged strict 30s issue and quote age.
# Same maximum 2 attempts, records actual measured HTTP response/duration.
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
 # Avoid sending seven requests at one instant. The second pass is separated
 # from the first on observed partial failure, but never extends the window.
 if [[ $retry == 2 ]];then
  delay=$(python - "$origin" <<'PY2'
import sys,time
print(max(0,int(sys.argv[1])+14-time.time()))
PY2
)
  sleep "$delay"
 fi
 for i in "${intervals[@]}"; do
  if ! test -s "prospective/$i.received"; then
   (
    start=$(date -u +%s%3N)
    code=$(curl -sS --max-time 6 -w '%{http_code}' "https://biquote.io/api/XAUUSD/ohlc?interval=$i&limit=1000" -o "prospective/$i.attempt$retry.tmp");rc=$?
    finish=$(date -u +%s%3N)
    printf '%s %s %s %s %s\n' "$i" "$retry" "$code" "$rc" "$((finish-start))" >> native_receipt_attempts.log
    if [[ $rc == 0 && $code == 200 ]];then
      mv "prospective/$i.attempt$retry.tmp" "prospective/$i.json" && printf '%s\n' "$finish" > "prospective/$i.received"
    fi
   )&
   sleep .22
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
```

## capturev4/lock_research_window.sh
```
#!/bin/bash
# Host automation for frozen research helpers; capturev2 is still the exact source/expiry gate.
set -u
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
scope=${1:?BOTH/M3/M5};origin=${2:?UTC aligned seconds}
tag=$(date -u -d "@$origin" +%Y%m%d_%H%M)
w="$ROOT/freshlock/$tag"
[[ ! -e "$w" ]] || { echo "Existing origin, never overwrite";exit 2;}
case "$scope" in BOTH) step=900;; M3) step=180;; M5) step=300;; *) exit 2;; esac
((origin%step==0)) || exit 2
# No late issue, and no overwriting earlier receipt locks. Each helper enforces own timing.
if [[ "$scope" == BOTH ]];then bash "$ROOT/capturev4/capture_window_v4.sh" "$scope" "$origin" &
else bash "$ROOT/capturev2/capture_window_v2.sh" "$scope" "$origin" & fi 
waitmarker(){
 while (( $(date -u +%s) < origin+29 )); do
  if test -s "$w/incumbent.log" && grep -q '^EMITTED ' "$w/incumbent.log"; then return 0;fi
  sleep .25
 done;return 1
}
waitjson(){
 f=$1
 while (( $(date -u +%s) < origin+29 ));do
  if test -s "$w/$f" && python -c 'import json,sys;json.load(open(sys.argv[1]))' "$w/$f" 2>/dev/null; then return 0;fi
  sleep .2
 done;return 1
}
run(){
 name=$1;shift
 "$@" > "$w/$name.tmp" 2>"$w/$name.err" && mv "$w/$name.tmp" "$w/$name.json" && cat "$w/$name.json"
 # A missing candidate is not a failed prediction or an executable defect.
}
(waitmarker && run m1_reversion_shadow python "$ROOT/m1open1527/issue_m1_reversion.py" "$w")&
if ((origin%120==0));then
 (waitmarker && run m2_shadow python "$ROOT/m2open1231/issue_m2_open_shadow.py" "$w/prospective" "$w/incumbent.log")&
 (waitjson m2_shadow.json && run m2_fade_shadow python "$ROOT/m2fade1642/issue_m2_fade.py" "$w")&
fi
if [[ "$scope" == BOTH || "$scope" == M3 ]];then
 (waitjson m3_shadow.json && run m3_follow_shadow python "$ROOT/m3follow1710/issue_m3_follow.py" "$w")&
fi
if [[ "$scope" == BOTH || "$scope" == M5 ]];then
 (waitmarker && run m5_open_shadow python "$ROOT/m5open1231/issue_m5_open_shadow.py" "$w/prospective" "$w/incumbent.log")&
 (waitjson m5_open_shadow.json && run m5_fade_shadow python "$ROOT/m5fade1558/issue_m5_fade.py" "$w")&
fi
if [[ "$scope" == BOTH ]];then
 (waitmarker && run m15_shadow python "$ROOT/m15open1231/issue_m15_open_shadow.py" "$w/prospective" "$w/incumbent.log")&
 (waitmarker && run m15_horizons_shadow python "$ROOT/m15horizon1734/issue_m15_horizons.py" "$w")&
 for tf in M30 H1 H4;do
  case "$tf" in M30)period=1800;;H1)period=3600;;H4)period=14400;;esac
  if ((origin%period==0));then
   (waitmarker && run "${tf,,}_shadow" python "$ROOT/higheropen1231/issue_higher_open_shadow.py" "$tf" "$w/prospective" "$w/incumbent.log")&
  fi
 done
fi
wait
```

## m15horizon1734/issue_m15_horizons.py
```
"""Freeze existing directional M15 rule into separate research-only endpoint horizons (30/45/90).
No production horizon change or late issuance.
"""
import datetime as dt,json,math,re,sys,time
from pathlib import Path
def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def issue(w,now):
 p=w/'prospective';q=json.loads((p/'quote.json').read_text());d=json.loads((p/'15m.json').read_text())
 qr=int((p/'quote.received').read_text());r=int((p/'15m.received').read_text())
 lines=(w/'incumbent.log').read_text().splitlines();f=lines[0].split()
 assert f[0]=='ISSUE' and f[2]=='QUOTE' and f[4]=='MID';issued,src,mid=ms(f[1]),ms(f[3]),float(f[5])
 assert q['symbol']==d['symbol']=='XAUUSD' and d['interval']=='15m' and q['marketState']=='open' and not q['stale'] and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask'] and mid==q['mid'] and ms(q['timestamp'])==src<=qr<=issued<=now and 0<=now-src<=15000
 e=[ms(l.split()[1]) for l in lines if l.startswith('EMITTED ')];assert len(e)==1 and issued<=e[0]<=now
 m=[re.fullmatch(r'NEXT_CLOSE M15 (BULLISH|BEARISH) start=(\S+) end=(\S+) model=(\S+)',l) for l in lines];m=[x for x in m if x];assert len(m)==1
 side,start,end,model=m[0].groups();start=ms(start);end=ms(end)
 assert start%900000==0 and end==start+900000 and start<=r<=issued<=now<start+30000
 prev=[tuple(float(b[k]) for k in ('open','high','low','close')) for b in d['bars'] if not b['isOpen'] and ms(b['openTime'])==start-900000]
 op=[float(b['open']) for b in d['bars'] if b['isOpen'] and ms(b['openTime'])==start]
 assert len(prev)==len(op)==1 and all(math.isfinite(v) for v in prev[0]+tuple(op)) and 0<prev[0][2]<=min(prev[0][0],prev[0][3])<=max(prev[0][0],prev[0][3])<=prev[0][1] and op[0]>0
 return dict(scope='M15_FIXED_RULE_HORIZON_RESEARCH',origin=start,issued=now,quote_src=src,receipt=r,anchor=prev[0][3],prior_ohlc=prev[0],opening_print=op[0],direction=1 if side=='BULLISH' else -1,incumbent_model=model,horizons=[dict(minutes=h,end=start+h*60000) for h in (30,45,90)])
if __name__=='__main__':print(json.dumps(issue(Path(sys.argv[1]),time.time_ns()//1000000),allow_nan=False))
```

## m15horizon1734/settle_m15_horizons.py
```
"""Exact independent M15 prior-close endpoint outcomes, never body label or tick ordering."""
import sys,json
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'freshlock'))
from settle_native_scopes import read_rows
def settle(w,actual):
 v=json.loads((w/'m15_horizons_shadow.json').read_text());a=v['origin'];direction=v['direction']
 assert v['scope']=='M15_FIXED_RULE_HORIZON_RESEARCH' and direction in (-1,1) and a%900000==0 and a<=v['issued']<a+30000 and 0<=v['issued']-v['quote_src']<=15000 and v['anchor']==v['prior_ohlc'][3]
 r,rows=read_rows(actual,'15m',15);assert rows.get(a-900000)==tuple(v['prior_ohlc'])
 out={}
 for h in v['horizons']:
  minutes=h['minutes'];b=h['end'];assert minutes in (30,45,90) and b==a+minutes*60000
  case=dict(origin=a,end=b,direction=direction,anchor=v['anchor'],status='pending')
  if r>=b and all(t in rows for t in range(a,b,900000)) and rows[a][0]==v['opening_print']:
   c=rows[b-900000][3];delta=c-v['anchor'];actual_dir=1 if delta>=.02 else -1 if delta<=-.02 else 0
   case.update(status='settled',actual=actual_dir,actual_close=c,correct=actual_dir==direction,receipt=r)
  out[str(minutes)]=case
 return out
if __name__=='__main__':print(json.dumps(settle(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
```

## m15horizon1734/summarize_m15_horizons.py
```
"""Count each native locked M15 endpoint horizon independently, nonoverlap and no duplicate."""
import json,sys
from pathlib import Path
from collections import defaultdict
def read(p):
 try:return json.loads(p.read_text())
 except(ValueError,OSError):return None
def summary(root):
 rows=defaultdict(dict)
 for p in sorted((root/'freshlock').glob('*/m15_horizons_shadow.json')):
  v=read(p)
  if not v or v.get('scope')!='M15_FIXED_RULE_HORIZON_RESEARCH' or not 0<=v['issued']-v['origin']<30000 or not 0<=v['issued']-v['quote_src']<=15000:continue
  a=v['origin']
  for h in v['horizons']:
   n=str(h['minutes']);b=h['end']
   if b!=a+int(n)*60000:continue
   case=dict(origin=a,end=b,direction=v['direction'],anchor=v['anchor'],status='pending');rows[n][a]=case
   for q in sorted(p.parent.glob('settled_m15_horizons_*.json')):
    t=(read(q) or {}).get(n)
    if not t or t.get('status')!='settled':continue
    if any(t.get(k)!=case[k] for k in ('origin','end','direction','anchor')) or t.get('receipt',0)<b or t.get('correct')!=(t.get('actual')==v['direction']):rows[n][a]['status']='conflict';break
    old=rows[n][a]
    if old['status']=='settled' and any(old.get(k)!=t.get(k) for k in ('actual','actual_close','correct')):rows[n][a]['status']='conflict';break
    rows[n][a]=t
 out={}
 for n,vs in sorted(rows.items()):
  c=defaultdict(int);last=-1
  for a,v in sorted(vs.items()):
   if v['status']=='conflict':c['conflict']+=1;continue
   if a<last:c['overlap_excluded']+=1;continue
   last=v['end']
   if v['status']!='settled':c['pending']+=1;continue
   c['settled']+=1;c['correct']+=int(v['correct'])
  out[n]=dict(c)
 return out
if __name__=='__main__':print(json.dumps(summary(Path(sys.argv[1])),indent=2))
```
