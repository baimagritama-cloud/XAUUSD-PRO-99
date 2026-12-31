# Weak timeframes: additional independent forward locks (31 Dec 2026)
 
User asked to continue, particularly M2/M3/M5 10/15, without altering
already-correct results. Native receipts at09:37:33 UTC settled outstanding:
- M1 09:24 both bullish correct (close3569.886 vs issue3569.353);
  candidate3/3 vs incumbent2/3 paired, incumbent strict4/12.
- M2 09:24 candidate bearish wrong, incumbent bullish correct,
  O3569.388 H3572.088 L3568.893 C3572.088. Candidate0/2, paired0/1
  vs1/1; audit-only incumbent3/6.
- M3 09:24 bearish wrong, actual bullish O3569.388 H3572.239
  L3568.893 C3570.984. Candidate13/26, paired6/11 vs2/11.
- M5 09:05 30m bullish correct close3570.552 vs anchor3564.851.
  09:20 10m and15m bullish correct close3573.132 and3570.552 vs
  anchor3565.180; 30m ends09:50 but overlaps09:05–09:35, excluded
  from independent accuracy. Independent M5 opening10m2/6,15m3/6,
  30m4/4. First quote-fade two actual locks correct2/2 vs base2/2;
  no incremental gain proven. User informed at16:38 WIB.

09:40 new M1 candidate bearish vs incumbent bullish, exact quote
3569.164 expires09:41; M2 candidate and incumbent bullish, native
open3568.633 expires09:42. Frozen M5 independent candidate bearish
all horizons, anchor3569.040, issued09:40:15.694, 10/15/30 endpoints
09:50/55/10:10. Quote-fade bearish also same base, issue09:40:15.854.
 
M15 prior opening specialist did not qualify (EV archive holdout1269/2720,
native newer paired4/15 versus10/15; four causality/feature parity checks
pass). Freeze existing SHA27348e37776dd4217d4483df3c90976381805b9734f3f4eaf66ef3b9b297450b.
Use exact observed M5 and native M15 opening equality and preceding24 complete
M5 input, current opening only, actual same-source three-M5 aggregate body
must equal native M15 closed OHLC before scoring. Issue helper
e80110bd9067f9669a5826e811b3a489bdb8d3f870809af2d21620df8bba2291,
settle helper90d4c9badb28d9477ec689777f17c1c8e6b45fdde479f563b9128dd330c8eab2.
No backdating and no executable/BUY-SELL changes.
 
M30/H1/H4 separate old frozen candidates did not qualify retrospectively,
but new forward-only helpers ready for their exact next aligned origins.
Require lower-native observed opening equality, matching prior complete
target aggregate, within30s/quote age15s; closing result must match
complete exact lower-frame aggregate AND native target. Existing all scopes
causality test PASS, both helpers compile. Issue helper
41ac58b1ce0750710555fb818387829b7b91db0065808a504d8d97976bb4522b,
settle6204fce0ad7438b7acf4a3c9b31a25fdc55c143410f5fe26e0a2f5d9a8d99015.
No current H1/H4 result fabricated. Research scores separate by timeframe.

09:40 M1 new correction bearish correct vs incumbent bullish wrong: 
native actual close3568.909, exact issue3569.164, receipt09:42:06.759.
New paired cumulative4/4 vs old2/4, sample small. 09:40 M2 both bullish
incorrect, actual O3568.633 H3570.239 L3567.861 C3567.928 bearish.
Original M2 specialist0/3; paired0/2 vs1/2. 09:42 M2 new bullish
(old MIXED) settles09:44; M3 bullish (old MIXED) settles09:45; 
M1 unconfirmed no new correction issuance.

At 09:42:37 froze another simple M2 hypothesis, using observed opening-to-issue
quote displacement (>=0.02, predict opposite; else abstain) but test **M2
body**, NOT M1 issue-mid nor M5 previous-close endpoint. All three disclosed
M2 specialist failures moved opposite first quote displacement; this 3/3
hypothetical retrospective observation is not independent evidence.
First new prospective 09:48 aligned lock planned. Independently compare same
native outcome, base specialist plus incumbent, and no backward issue.
Four directional tests pass. M2 fade issue SHA 
c93e27b56c1cb1f94c6bc824fb92c79e9cf4e57fc099e98656c49b4a25d7e9cb;
settlement4e8143c030a8e1908aa1e82a1bf548303da2cb72dd08fb5ab7c88aff33f6f5ed.
 
Fresh native retrospective distinct rows through09:40: M1 818, M5 392,
M15 226, M30 209, H1 176, H4 182, D1 499; zero conflicts.
Body replay hits M1 156/348, M2 52/129, M3 50/113, M5 98/204,
M15 56/114, M30 47/101,H1 26/54,H4 16/42,H8 5/11,H12 2/2,
D1 99/199; W1 withheld. M5 10m63/115,15m46/81,30m24/46;
M15 longer horizons37/61,29/44,16/24. Retrospective only.

09:42 M2 original bullish wrong, native O3568.237 H3568.850
L3567.085 C3567.277 bearish (receipt09:45:06.787); now 0/4, paired
0/2 vs1/2. This fourth case would also have been wrong for the newly frozen
M2 fade, but that lock was already in the past at freeze, so only confirm
exploratory counterfactual 3/4, not prospectively score it.
09:42 M3 bullish wrong O3568.237 H3568.850 L3566.177 C3566.368,
cumulative13/27. New09:45 M3 bearish, expires09:48; M1 unconfirmed.
 
09:45 M15 forward helper failed before issuance due wrong source training
boundary marker (60 vs actual300). Corrected marker; isolated loading
causal feature definitions and compilation PASS; revised issue SHA
bfd2300d5d95479d0cb35f278fe8df83adbd162bc1f8e8b03e47fd17120415fd.
Quote 09:45:07 was already >15s old when corrected, so no lock issued
nor backdated. Next exact 10:00 origin. Original native incumbent M15
MIXED, ends10:00. M5 opening09:45 10 bullish/15 bearish/30 bullish,
quote-fade 10 bearish vs base bullish, all overlap09:40 windows and
thus excluded from independent scoring; keep diagnostic rows separate.

09:45 M3 bearish correct actual O3566.719 H3568.200 L3564.533 C3565.068
receipt09:48:07.216, cumulative14/28. 09:48 new M3 bullish, expiry09:51.
09:48 M2 original specialist bullish; frozen M2-fade first actual lock
issued09:48:12.595 bearish, same native open3564.927 and observed quote
3565.499, original incumbent MIXED. Outcome pending09:50.

09:48 M2 actual native O3564.927 H3565.688 L3564.134 C3564.583
bearish, receipt09:51:08.574; original specialist bullish wrong (now0/5),
new opening fade bearish correct (first genuinely prospective1/1 versus
base0/1, incumbent MIXED). M3 same 09:48 start actual bullish
O3564.927 H3565.776 L3564.134 C3565.264, candidate bullish correct,
15/29 (51.72%), paired6/11 vs2/11 unchanged.
09:40 M5 10m bearish right actual3564.583 vs anchor3569.040, receipt
09:51:07.597. Independent opening10m3/7,15m3/6,30m4/4. New quote
fade3/3 vs frozen base3/3, no incremental gain. 09:20 30m bullish
wrong actual3564.583 vs3565.180 but overlaps previous09:05–09:35,
excluded from independent counts (disclosed as diagnostic).
09:40 15m/30m pending09:55/10:10. 09:45 overlapping all three
pending09:55/10:00/10:15; don't count duplicate intervals.
M1 still4/4 vs old2/4. No qualified production model or APK change.

## m2fade1642/issue_m2_fade.py
```python
"""Research-only fixed M2 early-move fade, paired with independently issued M2 specialist."""
import json,math,sys,time,datetime as dt
from pathlib import Path
def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def direction(o,q):
 if not all(math.isfinite(v) and v>0 for v in (o,q)):raise ValueError("invalid price")
 return -1 if q-o>=.02 else 1 if o-q>=.02 else 0
def issue(root,now):
 v=json.loads((root/'m2_shadow.json').read_text());q=json.loads((root/'prospective/quote.json').read_text())
 assert v['scope']=='M2_next_body_opening_research_only' and v['model_sha256']=='ea1b82ae8bc4fe5c2d60eb0dddda0a55aae7ed971474960f83754a387320007b'
 assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and v['quote_mid']==q['mid'] and 0<q['bid']<=q['mid']<=q['ask'] and v['quote_src']==ms(q['timestamp'])
 a=v['origin']*1000;b=v['end']*1000;assert a%120000==0 and b==a+120000 and a<=ms(v['issued'])<=now<a+30000 and 0<=now-v['quote_src']<=15000
 return dict(scope='M2_OPENING_FADE_BODY_RESEARCH',origin=a,end=b,issued=now,quote_src=v['quote_src'],opening_print=v['opening_print'],quote_mid=v['quote_mid'],incumbent=v['incumbent'],base=v['challenger'],challenger=direction(v['opening_print'],v['quote_mid']),model='M2_OPEN_FADE_002_BODY_V1')
if __name__=='__main__':print(json.dumps(issue(Path(sys.argv[1]),time.time_ns()//1000000),allow_nan=False))
```

## m2fade1642/settle_m2_fade.py
```python
"""Resolve the same exact native M2 candle-body outcome as its frozen specialist."""
import json,sys
from pathlib import Path
from issue_m2_fade import direction
def settle(root,basefile):
 v=json.loads((root/'m2_fade_shadow.json').read_text());a=json.loads(basefile.read_text())
 assert v['scope']=='M2_OPENING_FADE_BODY_RESEARCH' and v['model']=='M2_OPEN_FADE_002_BODY_V1' and v['origin']<=v['issued']<v['origin']+30000 and 0<=v['issued']-v['quote_src']<=15000
 assert v['origin']==a['origin']*1000 and v['end']==a['end']*1000 and v['opening_print']==a['opening_print'] and v['quote_mid']==a['quote_mid'] and v['base']==a['challenger'] and v['incumbent']==a['incumbent'] and v['challenger']==direction(v['opening_print'],v['quote_mid'])
 if a['status'] not in ('settled','abstained'):return dict(status='pending',**v)
 assert a['actual_receipt']>=v['end']
 return dict(status='settled' if v['challenger'] else 'abstained',**v,actual=a['actual'],actual_receipt=a['actual_receipt'],ohlc=a['ohlc'],base_correct=a['challenger_correct'],incumbent_correct=a['incumbent_correct'],challenger_correct=v['challenger']==a['actual'] if v['challenger'] else None)
if __name__=='__main__':print(json.dumps(settle(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
```

## m15open1231/issue_m15_open_shadow.py
```python
"""Frozen M15 opening specialist, actual research lock; no production change."""
import json,time,sys,hashlib,re,joblib,datetime
from pathlib import Path
root=Path(sys.argv[1]);log=Path(sys.argv[2])
source=Path(__file__).with_name('m15_opening.py').read_text()
sys.argv.insert(1,'unused-private-archive')
exec(source[:source.index('ev=archive()[300]')])
q=json.loads((root/'quote.json').read_text());d=json.loads((root/'5m.json').read_text())
r=int((root/'5m.received').read_text());qr=int((root/'quote.received').read_text())
now=time.time_ns()//1_000_000;src=int(pd.Timestamp(q['timestamp']).timestamp()*1000)
assert q['symbol']==d['symbol']=='XAUUSD' and d['interval']=='5m' and q['marketState']=='open' and not q['stale'] and 0<=now-src<=15000 and src<=qr<=now and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask']
origin=now//900000*900
assert 0<=now-origin*1000<30000 and origin*1000<=r<=now
rows=[];op=[]
for b in d['bars']:
 t=int(pd.Timestamp(b['openTime']).timestamp())
 if b['isOpen']:
  if t==origin:op.append(float(b['open']))
  continue
 if (t+300)*1000<=r and t<origin:rows.append(dict(ts=t,o=b['open'],h=b['high'],l=b['low'],c=b['close']))
assert len(op)==1 and np.isfinite(op[0]) and op[0]>0
native15=json.loads((root/'15m.json').read_text());r15=int((root/'15m.received').read_text())
assert native15['symbol']=='XAUUSD' and native15['interval']=='15m' and origin*1000<=r15<=now
op15=[float(b['open']) for b in native15['bars'] if b['isOpen'] and int(pd.Timestamp(b['openTime']).timestamp())==origin]
assert len(op15)==1 and abs(op15[0]-op[0])<1e-8
closed=validate(pd.DataFrame(rows),300);f=micro_three(closed);qf=f[f.ts==origin]
assert len(qf)==1 and bool(qf.iloc[0]['complete'])
z=qf.drop(columns=['ts','prev_close','scale','complete']).copy()
z['open_gap']=(op[0]-qf.prev_close)/qf.scale
z['hour_sin']=np.sin(2*np.pi*(origin%86400)/86400)
z['hour_cos']=np.cos(2*np.pi*(origin%86400)/86400)
assert z.notna().all(axis=1).iloc[0]
lines=log.read_text().splitlines();issue=lines[0].split();assert issue[0]=='ISSUE' and issue[2]=='QUOTE' and float(issue[5])==q['mid']
emitted=[int(pd.Timestamp(l.split()[1]).timestamp()*1000) for l in lines if l.startswith('EMITTED ')];assert len(emitted)==1 and emitted[0]<=now and 0<=emitted[0]-origin*1000<30000
line=next((x for x in lines if x.startswith('NEXT_CLOSE M15 ')),None);assert line is not None
m=re.match(r'NEXT_CLOSE M15 (\S+) start=(\S+) end=(\S+)',line);assert m
old={'BULLISH':1,'BEARISH':-1}.get(m.group(1),0)
assert int(pd.Timestamp(m.group(2)).timestamp())==origin and int(pd.Timestamp(m.group(3)).timestamp())==origin+900
p=Path(__file__).with_name('shadow_M15_open.joblib');digest=hashlib.sha256(p.read_bytes()).hexdigest()
assert digest=='27348e37776dd4217d4483df3c90976381805b9734f3f4eaf66ef3b9b297450b'
frozen=joblib.load(p);assert frozen['frame']=='M15';model=frozen['model'];threshold=frozen['threshold'];x=z.clip(-12,12).to_numpy(np.float32)
decision=int(pred(model,x,threshold)[0]);pro=model.predict_proba(x)[0];done=time.time_ns()//1000000
assert 0<=done-origin*1000<30000 and 0<=done-src<=15000
print(json.dumps(dict(scope='M15_next_body_opening_research_only',issued=datetime.datetime.fromtimestamp(done/1000,datetime.timezone.utc).isoformat(),origin=origin,end=origin+900,opening_print=op[0],quote_src=src,received=r,quote_mid=q['mid'],incumbent=old,challenger=decision,threshold=threshold,conditional_prob={int(k):float(v) for k,v in zip(model.classes_,pro)},model_sha256=digest),allow_nan=False))
```

## m15open1231/settle_m15_shadow.py
```python
"""Compare exact previously emitted M15 candidate with native M15 close body."""
import datetime as dt,json,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'freshlock'))
from settle_native_scopes import settle,read_rows,aggregate
def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def resolve(root,actual):
 v=json.loads((root/'m15_shadow.json').read_text());assert v['scope']=='M15_next_body_opening_research_only' and v['model_sha256']=='27348e37776dd4217d4483df3c90976381805b9734f3f4eaf66ef3b9b297450b'
 assert v['end']==v['origin']+900 and 0<=ms(v['issued'])-v['origin']*1000<30000 and 0<=ms(v['issued'])-v['quote_src']<=15000
 d=settle(root,actual)['M15']; assert d['start']==v['origin']*1000 and d['end']==v['end']*1000 and d['direction']==v['incumbent']
 if 'actual' not in d:return dict(status='pending',**v)
 r,lower=read_rows(actual,'5m',5);body=aggregate(lower,d['start'],d['end'],300000)
 if r<d['end'] or body is None or any(abs(x-y)>1e-8 for x,y in zip(body,d['ohlc'])):return dict(status='pending_lower_native_mismatch',**v)
 assert d['ohlc'][0]==v['opening_print'] and d['receipt']>=d['end']
 return dict(status='settled' if v['challenger'] else 'abstained',**v,actual=d['actual'],actual_receipt=d['receipt'],ohlc=d['ohlc'],incumbent_correct=d['correct'],challenger_correct=v['challenger']==d['actual'] if v['challenger'] else None)
if __name__=='__main__':print(json.dumps(resolve(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
```

## higheropen1231/issue_higher_open_shadow.py
```python
"""Frozen independent higher-timeframe opening candidate: M30/H1/H4, no production change."""
import sys,time,json,hashlib,joblib,re,datetime
from pathlib import Path
tf=sys.argv[1];root=Path(sys.argv[2]);log=Path(sys.argv[3]);sys.argv.insert(1,'unused-private-archive')
from higher_open import *
S={'M30':('5m',300,'30m',1800,'39037fd2e792e3b5607050d0c22212525239dee9a43554787e864a6a04204458'),'H1':('15m',900,'1h',3600,'5cc3400d0c8fe49bc201819aeaadea48e664bb0d93b7530e4942d7c224741b44'),'H4':('15m',900,'4h',14400,'b9f0afc11f0d1f96d11219ece01a2d9cd53673afcb64c1141d5bed22f380d8')}
bi,base,ti,target,digest=S[tf];q=json.loads((root/'quote.json').read_text());qr=int((root/'quote.received').read_text());now=time.time_ns()//1000000;src=int(pd.Timestamp(q['timestamp']).timestamp()*1000);origin=now//(target*1000)*target
assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and 0<=now-src<=15000 and src<=qr<=now and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask'] and 0<=now-origin*1000<30000
def prefix(i,step):
 d=json.loads((root/(i+'.json')).read_text());r=int((root/(i+'.received')).read_text());assert d['symbol']=='XAUUSD' and d['interval']==i and origin*1000<=r<=now
 rows=[];op=[]
 for b in d['bars']:
  t=int(pd.Timestamp(b['openTime']).timestamp())
  if b['isOpen']:
   if t==origin:op.append(float(b['open']))
   continue
  if (t+step)*1000<=r and t<origin:rows.append(dict(ts=t,o=b['open'],h=b['high'],l=b['low'],c=b['close']))
 assert len(op)==1 and np.isfinite(op[0]) and op[0]>0
 return validate(pd.DataFrame(rows),step),op[0],r
lo,op,r=prefix(bi,base);hi,op2,r2=prefix(ti,target);assert abs(op-op2)<1e-8
agg=aggregate(lo,base,target);prev=agg[agg.ts==origin-target];native=hi[hi.ts==origin-target]
assert len(prev)==len(native)==1 and np.allclose(prev[PCOLS].to_numpy(),native[PCOLS].to_numpy(),rtol=0,atol=1e-8)
qf=micro_three(lo,base);qf=qf[qf.ts==origin];assert len(qf)==1 and bool(qf.iloc[0]['complete'])
z=qf.drop(columns=['ts','prev_close','scale','complete']).copy();z['open_gap']=(op-qf.prev_close)/qf.scale;z['hour_sin']=np.sin(2*np.pi*(origin%86400)/86400);z['hour_cos']=np.cos(2*np.pi*(origin%86400)/86400);assert z.notna().all(axis=1).iloc[0]
lines=log.read_text().splitlines();issue=lines[0].split();assert issue[0]=='ISSUE' and issue[2]=='QUOTE' and float(issue[5])==q['mid']
emit=[int(pd.Timestamp(l.split()[1]).timestamp()*1000) for l in lines if l.startswith('EMITTED ')];assert len(emit)==1 and emit[0]<=now and 0<=emit[0]-origin*1000<30000
m=[re.fullmatch(r'(?:AUDIT_)?NEXT_CLOSE '+tf+r' (\S+) start=(\S+) end=(\S+) model=(\S+)',l) for l in lines];m=[x for x in m if x];assert len(m)==1;m=m[0];assert int(pd.Timestamp(m.group(2)).timestamp())==origin and int(pd.Timestamp(m.group(3)).timestamp())==origin+target
old={'BULLISH':1,'BEARISH':-1}.get(m.group(1),0)
p=Path(__file__).with_name(f'shadow_{tf}_open.joblib');assert hashlib.sha256(p.read_bytes()).hexdigest()==digest;frozen=joblib.load(p);assert frozen['frame']==tf
model=frozen['model'];threshold=frozen['threshold'];x=z.clip(-12,12).to_numpy(np.float32);decision=int(pred(model,x,threshold)[0]);pro=model.predict_proba(x)[0];done=time.time_ns()//1000000
assert 0<=done-origin*1000<30000 and 0<=done-src<=15000
print(json.dumps(dict(scope=tf+'_next_body_opening_research_only',issued=datetime.datetime.fromtimestamp(done/1000,datetime.timezone.utc).isoformat(),origin=origin,end=origin+target,opening_print=op,quote_src=src,received_lower=r,received_target=r2,quote_mid=q['mid'],incumbent=old,challenger=decision,threshold=threshold,conditional_prob={int(k):float(v) for k,v in zip(model.classes_,pro)},model_sha256=digest),allow_nan=False))
```

## higheropen1231/settle_higher_open_shadow.py
```python
"""Verify native target and exact complete lower-frame aggregation at maturity."""
import datetime as dt,json,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'freshlock'))
from settle_native_scopes import settle,read_rows,aggregate
S={'M30':('5m',5,30,'39037fd2e792e3b5607050d0c22212525239dee9a43554787e864a6a04204458'),'H1':('15m',15,60,'5cc3400d0c8fe49bc201819aeaadea48e664bb0d93b7530e4942d7c224741b44'),'H4':('15m',15,240,'b9f0afc11f0d1f96d11219ece01a2d9cd53673afcb64c1141d5bed22f380d8')}
def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def resolve(tf,root,actual):
 bi,base,target,digest=S[tf];v=json.loads((root/(tf.lower()+'_shadow.json')).read_text());assert v['scope']==tf+'_next_body_opening_research_only' and v['model_sha256']==digest
 assert v['end']==v['origin']+target*60 and 0<=ms(v['issued'])-v['origin']*1000<30000 and 0<=ms(v['issued'])-v['quote_src']<=15000
 d=settle(root,actual)[tf];assert d['start']==v['origin']*1000 and d['end']==v['end']*1000 and d['direction']==v['incumbent']
 if 'actual' not in d:return dict(status='pending',**v)
 rec,lower=read_rows(actual,bi,base);step=base*60000;body=aggregate(lower,d['start'],d['end'],step)
 if rec<d['end'] or body is None or any(abs(x-y)>1e-8 for x,y in zip(body,d['ohlc'])):return dict(status='pending_lower_native_mismatch',**v)
 assert d['ohlc'][0]==v['opening_print'] and d['receipt']>=d['end']
 return dict(status='settled' if v['challenger'] else 'abstained',**v,actual=d['actual'],actual_receipt=d['receipt'],ohlc=d['ohlc'],incumbent_correct=d['correct'],challenger_correct=v['challenger']==d['actual'] if v['challenger'] else None)
if __name__=='__main__':print(json.dumps(resolve(sys.argv[1],*map(Path,sys.argv[2:])),indent=2,allow_nan=False))
```

## specialist1639/summarize_specialists.py
```python
"""Count immutable receipt-locked native body candidates per timeframe, separate scopes."""
import json,sys,datetime
from pathlib import Path
from collections import defaultdict
S={'M2':120,'M15':900,'M30':1800,'H1':3600,'H4':14400}
def ms(s):return int(datetime.datetime.fromisoformat(s).timestamp()*1000)
def summarize(root,tf):
 rows={};keys=('scope','origin','end','issued','quote_src','opening_print','incumbent','challenger','model_sha256')
 for p in sorted((root/'freshlock').glob('*/'+tf.lower()+'_shadow.json')):
  try:v=json.loads(p.read_text())
  except ValueError:continue
  if not all(k in v for k in keys) or v['scope']!=tf+'_next_body_opening_research_only' or not (v['end']==v['origin']+S[tf] and 0<=ms(v['issued'])-v['origin']*1000<30000 and 0<=ms(v['issued'])-v['quote_src']<=15000):continue
  a=v['origin'];rows[a]=dict(v,status='pending')
  for f in sorted(p.parent.glob('settled_'+tf.lower()+'_shadow_*.json')):
   try:d=json.loads(f.read_text())
   except ValueError:continue
   if any(d.get(k)!=v[k] for k in keys):rows[a]['status']='conflict';break
   if d.get('status') not in ('settled','abstained'):continue
   if d.get('actual_receipt',0)<v['end']*1000 or d.get('actual') not in (-1,0,1) or d.get('challenger_correct')!=(d['challenger']==d['actual'] if d['challenger'] else None):rows[a]['status']='conflict';break
   if rows[a]['status'] in ('settled','abstained') and any(rows[a].get(k)!=d.get(k) for k in ('actual','ohlc','incumbent_correct','challenger_correct')):rows[a]['status']='conflict';break
   rows[a]=d
 c=defaultdict(int);last=-1
 for a,v in sorted(rows.items()):
  if v['status']=='conflict':c['conflict']+=1;continue
  if not v['challenger']:c['abstained']+=1;continue
  if a<last:c['overlap_excluded']+=1;continue
  last=v['end']
  if v['status']!='settled':c['pending']+=1;continue
  c['settled']+=1;c['correct']+=int(v['challenger_correct'])
  if v['incumbent']:
   c['paired']+=1;c['candidate_paired_correct']+=int(v['challenger_correct']);c['incumbent_paired_correct']+=int(bool(v['incumbent_correct']))
 return dict(c)
if __name__=='__main__':print(json.dumps({tf:summarize(Path(sys.argv[1]),tf) for tf in S},indent=2))
```
