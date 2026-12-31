# M2 independent prospective opening audit
31 Dec 2026, 16:20 WIB. The owner requested retesting weaker timeframes first.
 
M2 previous production-like audit-only actual body direction was 2/5 (40%),
with neutral/MIXED abstentions separate. Chronological native replay 49/129
(38%). Existing separate frozen EVTrade-BID M2 ridge candidate threshold0.40
did not pass retrospective qualification: EV holdout10976/23949, newer
native paired40/84 vs34/84, most recent6/12 vs6/12. No APK promotion.
 
Use frozen original candidate from private archive training (no raw transfer):
SHA256 ea1b82ae8bc4fe5c2d60eb0dddda0a55aae7ed971474960f83754a387320007b.
Issue helper SHA256 2c63ab10bbae2b15ab6ef9f183927fcf95738c0347337e082070c92daf41fda5,
resolve helper db2527bdf9fd874acec646161d2ebc7134c27f72d1f54824460d04cdf5ed0110.
Uses 24 complete prior M1 bars and observed first native opening, no current
high/low/close or future access. Four existing causality and feature
parity checks PASS. Exact M2 body outcome from two consecutive native closed
M1 bars; verify original partial open, prior prefix equality, actual receipt
after expiry. Compare same scope and incumbent, distinguish abstentions.
 
First lock 09:20:11.108 UTC, source09:20:08, native observed open3565.275,
challenger bearish (score.45923), incumbent MIXED, expiry09:22. No claim
until native close.
 
M5 09:05 original bullish10m correct actual3567.918 vs anchor3564.851;
first new M5 quote-fade also bullish correct, same base (1/1 vs1/1; no
gain proven). 15m bearish wrong actual3565.180, 30m pending09:35.
Independent frozen opening10m1/5,15m2/5,30m3/3. New 09:20 exact
M5 opening at09:20:11.222 with previous native close3565.180 and quote
3565.028, bullish all three horizons; separate quote-fade bullish10m
issued09:20:11.453. Endpoints09:30/35/50. 30m overlaps the prior
09:05–09:35 lock; exclude independent 30m scoring.

M2 09:20 first forward candidate bearish was incorrect: actual native
receipt09:22:07.203 O3565.275 H3566.699 L3564.788 C3566.656 bullish.
Incumbent MIXED, no paired directional score; new candidate0/1.
09:21 M3 locked bullish (issue09:21:09.724, open3566.443, old MIXED),
pending09:24. No forced accuracy.

09:21 M3 candidate bullish correct, O3566.443 H3569.589 L3564.788 C3569.130
(native receipt09:24:06.938), cumulative13/25 (52%), paired6/11 vs2/11.
09:24 new M1 both bullish, issue-mid3569.353 expiry09:25;
M2 challenger bearish vs old bullish issued09:24:10.962,
open3569.388 expiry09:26; M3 challenger bearish vs old MIXED
issued09:24:10.740 expiry09:27. All pending. No production change.

## Frozen issue
```python
"""Frozen M2 opening specialist, actual research lock; no production change."""
import json,time,sys,hashlib,re,joblib,datetime
from pathlib import Path
root=Path(sys.argv[1]);log=Path(sys.argv[2])
source=Path(__file__).with_name('m2_opening.py').read_text()
sys.argv.insert(1,'unused-private-archive')
exec(source[:source.index('ev=archive()[60]')])
q=json.loads((root/'quote.json').read_text());d=json.loads((root/'1m.json').read_text())
r=int((root/'1m.received').read_text());qr=int((root/'quote.received').read_text())
now=time.time_ns()//1_000_000;src=int(pd.Timestamp(q['timestamp']).timestamp()*1000)
assert q['symbol']==d['symbol']=='XAUUSD' and d['interval']=='1m' and q['marketState']=='open' and not q['stale'] and 0<=now-src<=15000 and src<=qr<=now and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask']
origin=now//120000*120
assert 0<=now-origin*1000<30000 and origin*1000<=r<=now
rows=[];op=[]
for b in d['bars']:
 t=int(pd.Timestamp(b['openTime']).timestamp())
 if b['isOpen']:
  if t==origin:op.append(float(b['open']))
  continue
 if (t+60)*1000<=r and t<origin:rows.append(dict(ts=t,o=b['open'],h=b['high'],l=b['low'],c=b['close']))
assert len(op)==1 and np.isfinite(op[0]) and op[0]>0
closed=validate(pd.DataFrame(rows),60);f=micro_three(closed);qf=f[f.ts==origin]
assert len(qf)==1 and bool(qf.iloc[0]['complete'])
z=qf.drop(columns=['ts','prev_close','scale','complete']).copy()
z['open_gap']=(op[0]-qf.prev_close)/qf.scale
z['hour_sin']=np.sin(2*np.pi*(origin%86400)/86400)
z['hour_cos']=np.cos(2*np.pi*(origin%86400)/86400)
assert z.notna().all(axis=1).iloc[0]
lines=log.read_text().splitlines();issue=lines[0].split();assert issue[0]=='ISSUE' and issue[2]=='QUOTE' and float(issue[5])==q['mid']
emitted=[int(pd.Timestamp(l.split()[1]).timestamp()*1000) for l in lines if l.startswith('EMITTED ')];assert len(emitted)==1 and emitted[0]<=now and 0<=emitted[0]-origin*1000<30000
line=next((x for x in lines if x.startswith('AUDIT_NEXT_CLOSE M2 ')),None);assert line is not None
m=re.match(r'AUDIT_NEXT_CLOSE M2 (\S+) start=(\S+) end=(\S+)',line);assert m
old={'BULLISH':1,'BEARISH':-1}.get(m.group(1),0)
assert int(pd.Timestamp(m.group(2)).timestamp())==origin and int(pd.Timestamp(m.group(3)).timestamp())==origin+120
p=Path(__file__).with_name('shadow_M2_open.joblib');digest=hashlib.sha256(p.read_bytes()).hexdigest()
assert digest=='ea1b82ae8bc4fe5c2d60eb0dddda0a55aae7ed971474960f83754a387320007b'
frozen=joblib.load(p);assert frozen['frame']=='M2';model=frozen['model'];threshold=frozen['threshold'];x=z.clip(-12,12).to_numpy(np.float32)
decision=int(pred(model,x,threshold)[0]);pro=model.predict_proba(x)[0];done=time.time_ns()//1000000
assert 0<=done-origin*1000<30000 and 0<=done-src<=15000
print(json.dumps(dict(scope='M2_next_body_opening_research_only',issued=datetime.datetime.fromtimestamp(done/1000,datetime.timezone.utc).isoformat(),origin=origin,end=origin+120,opening_print=op[0],quote_src=src,received=r,quote_mid=q['mid'],incumbent=old,challenger=decision,threshold=threshold,conditional_prob={int(k):float(v) for k,v in zip(model.classes_,pro)},model_sha256=digest),allow_nan=False))
```

## Settlement
```python
"""Compare exact previously emitted M2 candidate with native 2xM1 close body."""
import datetime as dt,json,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'freshlock'))
from settle_native_scopes import settle
def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def resolve(root,actual):
 v=json.loads((root/'m2_shadow.json').read_text());assert v['scope']=='M2_next_body_opening_research_only' and v['model_sha256']=='ea1b82ae8bc4fe5c2d60eb0dddda0a55aae7ed971474960f83754a387320007b'
 assert v['end']==v['origin']+120 and 0<=ms(v['issued'])-v['origin']*1000<30000 and 0<=ms(v['issued'])-v['quote_src']<=15000
 d=settle(root,actual)['M2']; assert d['start']==v['origin']*1000 and d['end']==v['end']*1000 and d['direction']==v['incumbent']
 if 'actual' not in d:return dict(status='pending',**v)
 assert d['ohlc'][0]==v['opening_print'] and d['receipt']>=d['end']
 return dict(status='settled' if v['challenger'] else 'abstained',**v,actual=d['actual'],actual_receipt=d['receipt'],ohlc=d['ohlc'],incumbent_correct=d['correct'],challenger_correct=v['challenger']==d['actual'] if v['challenger'] else None)
if __name__=='__main__':print(json.dumps(resolve(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
```
