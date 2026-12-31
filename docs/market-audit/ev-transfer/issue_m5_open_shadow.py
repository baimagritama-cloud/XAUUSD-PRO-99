"""Frozen independent M5 opening models. Live issue only, no future OHLC or retraining."""
import sys,time,json,hashlib,joblib,re,datetime
from pathlib import Path
root=Path(sys.argv[1]);log=Path(sys.argv[2]);sys.argv.insert(1,'unused-private-archive')
from m5_opening_horizons import *
q=json.loads((root/'quote.json').read_text());qr=int((root/'quote.received').read_text());src=int(pd.Timestamp(q['timestamp']).timestamp()*1000);now=time.time_ns()//1_000_000;origin=now//300000*300
assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and 0<=now-src<=15000 and src<=qr<=now and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask'];assert 0<=now-origin*1000<30000

def read_prefix(interval,step):
 d=json.loads((root/(interval+'.json')).read_text());r=int((root/(interval+'.received')).read_text());assert d['symbol']=='XAUUSD' and d['interval']==interval and origin*1000<=r<=now
 rows=[];op=[]
 for b in d['bars']:
  t=int(pd.Timestamp(b['openTime']).timestamp())
  if b['isOpen']:
   if t==origin:op.append(float(b['open']))
   continue
  if (t+step)*1000<=r and t<origin:rows.append(dict(ts=t,o=b['open'],h=b['high'],l=b['low'],c=b['close']))
 assert len(op)==1 and np.isfinite(op[0]) and op[0]>0
 return validate(pd.DataFrame(rows),step),op[0],r
m1,open1,r1=read_prefix('1m',60);m5,open5,r5=read_prefix('5m',300);assert abs(open1-open5)<1e-8
f=micro_three(m1);qf=f[f.ts==origin];assert len(qf)==1 and bool(qf.iloc[0]['complete']);assert len(m5) and m5.iloc[-1].ts==origin-300
anchor=float(m5.iloc[-1].c);assert abs(float(qf.iloc[0].prev_close)-anchor)<1e-8
z=qf.drop(columns=['ts','prev_close','scale','complete']).copy();z['open_gap']=(open1-qf.prev_close)/qf.scale;z['hour_sin']=np.sin(2*np.pi*(origin%86400)/86400);z['hour_cos']=np.cos(2*np.pi*(origin%86400)/86400);assert z.notna().all(axis=1).iloc[0];x=z.clip(-12,12).to_numpy(np.float32)
lines=log.read_text().splitlines();issue=lines[0].split();assert issue[0]=='ISSUE' and issue[2]=='QUOTE' and float(issue[5])==q['mid'];emitted=[int(pd.Timestamp(l.split()[1]).timestamp()*1000) for l in lines if l.startswith('EMITTED ')];assert len(emitted)==1 and emitted[0]<=now and 0<=emitted[0]-origin*1000<30000
DIGESTS={10:'1d2df5ce02710af5da67f06331b821a68f18ad3167bf74a554170ff50b0e513d',15:'3418716ec1f7a4d97d82ebcba5ffa189636b964849870542a44760918c58a33a',30:'f66d766301f2cbf26f8c52a16f4b2fedf0e59abe8914e64516638fe42e5b52cf'}
results=[]
for h,digest in DIGESTS.items():
 l=next((l for l in lines if l.startswith(f'M5_HORIZON {h} ')),None);assert l is not None
 m=re.match(r'M5_HORIZON (\d+) (-?\d) anchor=([\d.]+) cutoff=(\S+) end=(\S+)',l);assert m
 assert int(m.group(1))==h and abs(float(m.group(3))-anchor)<1e-8 and int(pd.Timestamp(m.group(4)).timestamp())==origin and int(pd.Timestamp(m.group(5)).timestamp())==origin+h*60
 p=Path(__file__).with_name(f'shadow_M5_open_{h}m.joblib');assert hashlib.sha256(p.read_bytes()).hexdigest()==digest
 frozen=joblib.load(p);assert frozen['frame']=='M5' and frozen['horizon_minutes']==h;m0=frozen['model'];threshold=frozen['threshold'];decision=int(pred(m0,x,threshold)[0]);prob=m0.predict_proba(x)[0]
 results.append(dict(horizon_minutes=h,end=origin+h*60,incumbent=int(m.group(2)),challenger=decision,threshold=threshold,conditional_prob={int(k):float(v) for k,v in zip(m0.classes_,prob)},model_sha256=digest))
done=time.time_ns()//1_000_000;assert 0<=done-origin*1000<30000 and 0<=done-src<=15000
print(json.dumps(dict(scope='M5_opening_endpoint_research_only',issued=datetime.datetime.fromtimestamp(done/1000,datetime.timezone.utc).isoformat(),origin=origin,anchor=anchor,opening_print=open1,quote_src=src,received1m=r1,received5m=r5,quote_mid=q['mid'],horizons=results),allow_nan=False))
