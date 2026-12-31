"""Frozen M5 research-only 10m swing-retest exception from 08:25 audit.
No future data; compare exact incumbent M5 10-minute decision; never emits trade or changes app."""
import sys,json,datetime,time,hashlib,re
from pathlib import Path
import numpy as np
import pandas as pd
from datetime import timezone
root=Path(sys.argv[1]);log=Path(sys.argv[2])
q=json.loads((root/'quote.json').read_text())
d=json.loads((root/'5m.json').read_text())
r=int((root/'5m.received').read_text()); qr=int((root/'quote.received').read_text())
now=time.time_ns()//1_000_000;src=int(pd.Timestamp(q['timestamp']).timestamp()*1000)
assert q['symbol']=='XAUUSD' and d['symbol']=='XAUUSD' and d['interval']=='5m' and q['marketState']=='open' and not q['stale'] and 0<=now-src<=15_000 and src<=qr<=now and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask']
rows=[]
for b in d['bars']:
 if b['isOpen']:continue
 ts=int(pd.Timestamp(b['openTime']).timestamp())
 vals=[float(b[k]) for k in ('open','high','low','close')]
 assert ts%300==0 and all(np.isfinite(v) and v>0 for v in vals) and vals[1]>=max(vals) and vals[2]<=min(vals) and (ts+300)*1000<=r
 rows.append([ts,*vals])
df=pd.DataFrame(rows,columns=['ts','o','h','l','c']).drop_duplicates().sort_values('ts')
assert not df.ts.duplicated().any()
origin=int(df.ts.iloc[-1]+300);anchor=float(df.c.iloc[-1])
# Lock promptly at actual boundary; never reinterpret a late saved forecast.
assert 0<=now-origin*1000<=30_000 and origin*1000<=r<=now
line=next((x for x in log.read_text().splitlines() if x.startswith('M5_HORIZON 10 ')),None)
assert line is not None
m=re.match(r'M5_HORIZON 10 (-?[01]) anchor=([0-9.]+) cutoff=(\S+) end=(\S+)',line);assert m
old=int(m.group(1)); assert abs(float(m.group(2))-anchor)<1e-9 and int(pd.Timestamp(m.group(3)).timestamp())==origin and int(pd.Timestamp(m.group(4)).timestamp())==origin+600
# Same rule and windows as reversal_exception.py, no change after research selection.
assert len(df)>=14 and (df.ts.tail(14).diff().dropna()==300).all()
c=df.c;prev=c.shift();tr=pd.concat([df.h-df.l,(df.h-prev).abs(),(df.l-prev).abs()],axis=1).max(axis=1)
scale=float(tr.shift().rolling(12,min_periods=12).median().iloc[-1]);assert scale>0
mom=float((c-c.shift(3)).iloc[-1]/scale);low=float(df.l.shift().rolling(12).min().iloc[-1]);high=float(df.h.shift().rolling(12).max().iloc[-1])
last=df.iloc[-1];span=float(last.h-last.l);loc=float((last.c-last.l)/span) if span>0 else float('nan')
side=1 if mom<=-1 and last.l<=low+.15*scale and loc>=.55 else -1 if mom>=1 and last.h>=high-.15*scale and loc<=.45 else 0
changed=old!=0 and side==-old;candidate=side if changed else old
print(json.dumps(dict(scope='M5_10m_swing_retest_research_only',issued=datetime.datetime.fromtimestamp(now/1000,timezone.utc).isoformat(),origin=origin,end=origin+600,anchor=anchor,quote_src=src,received=r,quote_mid=q['mid'],incumbent=old,trigger=side,challenger=candidate,changed=bool(changed),model_sha256=hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),mom=mom,scale=scale,location=loc),allow_nan=False))
