"""M3 independent opening-context candidate, frozen offline model.
No production change, no future OHLC. Compare actual host incumbent at the same origin."""
import json,time,sys,hashlib,re,joblib,datetime
from pathlib import Path
root=Path(sys.argv[1]);log=Path(sys.argv[2])
# Import only the causal feature functions and inference; never retrain here.
source=Path(__file__).with_name('m3_opening.py').read_text()
sys.argv.insert(1,'unused-private-archive')
exec(source[:source.index('ev=archive()[60]')])
q=json.loads((root/'quote.json').read_text());d=json.loads((root/'1m.json').read_text())
r=int((root/'1m.received').read_text());qr=int((root/'quote.received').read_text())
now=time.time_ns()//1_000_000;src=int(pd.Timestamp(q['timestamp']).timestamp()*1000)
assert q['symbol']=='XAUUSD' and d['symbol']=='XAUUSD' and d['interval']=='1m' and q['marketState']=='open' and not q['stale'] and 0<=now-src<=15000 and src<=qr<=now and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask']
origin=now//180000*180
assert 0<=now-origin*1000<=30000 and origin*1000<=r<=now, "outside M3 issue window"
rows=[];op=[]
for b in d['bars']:
 t=int(pd.Timestamp(b['openTime']).timestamp())
 if b['isOpen']:
    if t==origin:op.append(float(b['open']))
    continue
 if (t+60)*1000<=r and t<origin:
    rows.append(dict(ts=t,o=b['open'],h=b['high'],l=b['low'],c=b['close']))
assert len(op)==1 and np.isfinite(op[0]) and op[0]>0
closed=validate(pd.DataFrame(rows),60)
f=micro_three(closed);qf=f[f.ts==origin]
assert len(qf)==1 and bool(qf.iloc[0]['complete'])
z=qf.drop(columns=['ts','prev_close','scale','complete']).copy()
z['open_gap']=(op[0]-qf.prev_close)/qf.scale
z['hour_sin']=np.sin(2*np.pi*(origin%86400)/86400)
z['hour_cos']=np.cos(2*np.pi*(origin%86400)/86400)
assert z.notna().all(axis=1).iloc[0]
line=next((x for x in log.read_text().splitlines() if x.startswith('NEXT_CLOSE M3 ')),None)
assert line is not None
m=re.match(r'NEXT_CLOSE M3 (\S+) start=(\S+) end=(\S+)',line);assert m
old={'BULLISH':1,'BEARISH':-1}.get(m.group(1),0)
assert int(pd.Timestamp(m.group(2)).timestamp())==origin and int(pd.Timestamp(m.group(3)).timestamp())==origin+180
p=Path(__file__).with_name('shadow_M3_open.joblib')
digest=hashlib.sha256(p.read_bytes()).hexdigest()
assert digest=='f036cf3eaf5acb91b649b972e51426e6e0866cc012a8070651eeb29b460eaeb7', 'frozen M3 model digest mismatch'
frozen=joblib.load(p);model=frozen['model'];threshold=frozen['threshold'];x=z.clip(-12,12).to_numpy(np.float32)
decision=int(pred(model,x,threshold)[0]);pro=model.predict_proba(x)[0]
print(json.dumps(dict(scope='M3_next_body_opening_research_only',issued=datetime.datetime.fromtimestamp(now/1000,datetime.timezone.utc).isoformat(),origin=origin,end=origin+180,opening_print=op[0],quote_src=src,received=r,quote_mid=q['mid'],incumbent=old,challenger=decision,threshold=threshold,conditional_prob={int(k):float(v) for k,v in zip(model.classes_,pro)},model_sha256=digest),allow_nan=False))
