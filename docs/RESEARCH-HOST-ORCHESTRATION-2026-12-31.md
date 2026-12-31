# Host research automation only

Separate from Android production. Exact existing receipt gates retained. Shell syntax and Python compilation pass; dry-run on 09:51 native receipts with scope since 08:30 produces no extra matured outcomes. No new forecast issued by dry-run.

## Lock orchestrator
```bash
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
bash "$ROOT/capturev2/capture_window_v2.sh" "$scope" "$origin" & 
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
if [[ "$scope" == BOTH || "$scope" == M5 ]];then
 (waitmarker && run m5_open_shadow python "$ROOT/m5open1231/issue_m5_open_shadow.py" "$w/prospective" "$w/incumbent.log")&
 (waitjson m5_open_shadow.json && run m5_fade_shadow python "$ROOT/m5fade1558/issue_m5_fade.py" "$w")&
fi
if [[ "$scope" == BOTH ]];then
 (waitmarker && run m15_shadow python "$ROOT/m15open1231/issue_m15_open_shadow.py" "$w/prospective" "$w/incumbent.log")&
 for tf in M30 H1 H4;do
  case "$tf" in M30)period=1800;;H1)period=3600;;H4)period=14400;;esac
  if ((origin%period==0));then
   (waitmarker && run "${tf,,}_shadow" python "$ROOT/higheropen1231/issue_higher_open_shadow.py" "$tf" "$w/prospective" "$w/incumbent.log")&
  fi
 done
fi
wait
```

## Settlement orchestrator
```python
"""Settle only matured, previously receipt-locked research scopes from an actual native receipt directory.
Atomic writes, no new issue, no reconstruction of missing historical locks.
"""
import json,sys,subprocess,datetime,re
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];actual=Path(sys.argv[1]).resolve();tag=sys.argv[2];dry='--dry-run' in sys.argv
assert re.fullmatch(r'\d{4}',tag)
since=next((x.split('=',1)[1] for x in sys.argv[3:] if x.startswith('--since=')),None)
if since:assert re.fullmatch(r'\d{8}_\d{4}',since)
def read(p):
 try:return json.loads(p.read_text())
 except (OSError,ValueError):return None
def received(i):
 try:return int((actual/(i+'.received')).read_text())
 except (OSError,ValueError):return 0
def prior_done(w,pat):
 return any(isinstance(v,dict) and v.get('status') in ('settled','abstained') and 'actual' in v for p in w.glob(pat) if (v:=read(p)))
def run(args,out):
 if out.exists():return read(out)
 print('SETTLE',out.relative_to(ROOT),flush=True)
 if dry:return
 r=subprocess.run([sys.executable,*map(str,args)],cwd=ROOT,capture_output=True,text=True)
 if r.returncode:
  print('WITHHELD',r.stderr[-350:],flush=True);return
 try:v=json.loads(r.stdout)
 except ValueError:print('WITHHELD invalid JSON',flush=True);return
 tmp=out.with_suffix('.tmp');tmp.write_text(json.dumps(v,indent=2,allow_nan=False)+'\n');tmp.replace(out);return v
S={'m1':('1m','m1_reversion_shadow.json','m1open1527/settle_m1_reversion.py','settled_m1_reversion_*.json',1000),
'm2':('1m','m2_shadow.json','m2open1231/settle_m2_shadow.py','settled_m2_shadow_*.json',1),
'm15':('15m','m15_shadow.json','m15open1231/settle_m15_shadow.py','settled_m15_shadow_*.json',1),
'm30':('30m','m30_shadow.json','higheropen1231/settle_higher_open_shadow.py','settled_m30_shadow_*.json',1),
'h1':('1h','h1_shadow.json','higheropen1231/settle_higher_open_shadow.py','settled_h1_shadow_*.json',1),
'h4':('4h','h4_shadow.json','higheropen1231/settle_higher_open_shadow.py','settled_h4_shadow_*.json',1)}
for w in sorted((ROOT/'freshlock').glob('20*')):
 if not w.is_dir() or (since and w.name<since) or not (w/'incumbent.log').exists():continue
 if not any(l.startswith('EMITTED ') for l in (w/'incumbent.log').read_text().splitlines()):continue
 # Native result helper when a new actual directional or MIXED scope matures.
 old={}
 for p in w.glob('settled_native_*.json'):
  for tf,v in (read(p) or {}).items():
   if 'actual' in v:old[tf]=v
 native_i={'M1':'1m','M2':'1m','M3':'1m','M5':'5m','M15':'15m','M30':'30m','H1':'1h','H4':'4h','H8':'4h','H12':'4h','D1':'1d'}
 matured=False
 for line in (w/'incumbent.log').read_text().splitlines():
  a=re.fullmatch(r'(?:AUDIT_)?NEXT_CLOSE (\w+) \S+ start=\S+ end=(\S+) model=\S+',line)
  if not a:
   b=re.fullmatch(r'M1 EVALUATED (?:bullish|bearish) anchor=[\d.]+ end=(\S+) model=\S+',line)
   if not b:continue
   tf,end='M1',b[1]
  else:tf,end=a.groups()
  if tf in native_i and tf not in old and received(native_i[tf])>=int(datetime.datetime.fromisoformat(end).timestamp()*1000):matured=True
 if matured:run(['freshlock/settle_native_scopes.py',w,actual],w/f'settled_native_{tag}.json')
 # M3 exact native close, unique file by original lock.
 v=read(w/'m3_shadow.json');o=ROOT/'m3open1231'/f"settled_m3_{w.name[-4:]}.json"
 if v and not o.exists() and received('1m')>=v['end']*1000:run(['m3open1231/settle_m3_shadow.py',w/'m3_shadow.json',actual/'1m.json',actual/'1m.received'],o)
 for tf,(i,lock,script,pat,unit) in S.items():
  v=read(w/lock);out=w/pat.replace('*',tag)
  if not v or prior_done(w,pat) or received(i)<v['end']*(1000 if unit==1 else 1):continue
  args=[script,w,actual] if tf in ('m1','m2','m15') else [script,tf.upper(),w,actual]
  run(args,out)
 v=read(w/'m5_open_shadow.json')
 if v:
  done={h for p in w.glob('settled_m5_open_*.json') for h,a in (read(p) or {}).items() if a.get('status')=='settled'}
  if any(str(h['horizon_minutes']) not in done and received('5m')>=h['end']*1000 for h in v['horizons']):run(['m5open1231/settle_m5_open_shadow.py',w,actual/'5m.json',actual/'5m.received'],w/f'settled_m5_open_{tag}.json')
 # New corrections use exactly the prior validated base outcome.
 for tf,lock,basepat,script in [('m2','m2_fade_shadow.json','settled_m2_shadow_*.json','m2fade1642/settle_m2_fade.py'),('m5','m5_fade_shadow.json','settled_m5_open_*.json','m5fade1558/settle_m5_fade.py')]:
  v=read(w/lock);pat=f'settled_{tf}_fade_*.json'
  if not v or prior_done(w,pat):continue
  for p in reversed(sorted(w.glob(basepat))):
   d=read(p);a=d if tf=='m2' else (d or {}).get('10')
   if a and a.get('status') in ('settled','abstained') and 'actual' in a:run([script,w,p],w/pat.replace('*',tag));break
```
