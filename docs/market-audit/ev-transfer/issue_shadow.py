import json,datetime,time,hashlib,joblib,sys
from pathlib import Path
from shadow_features import validate,last_features,pred
import pandas as pd
root=Path(sys.argv[1])
d=json.loads((root/'5m.json').read_text());q=json.loads((root/'quote.json').read_text())
receipt=int((root/'5m.received').read_text());qreceipt=int((root/'quote.received').read_text())
assert d['symbol']=='XAUUSD' and d['interval']=='5m' and q['symbol']=='XAUUSD' and q['marketState']=='open' and not q.get('stale',True)
source=min(qreceipt,int(pd.Timestamp(q['timestamp']).timestamp()*1000))
now=time.time_ns()//1000000;assert 0<=now-source<=15000 and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask']
df=validate(pd.DataFrame([dict(ts=int(pd.Timestamp(b['openTime']).timestamp()),o=b['open'],h=b['high'],l=b['low'],c=b['close']) for b in d['bars'] if not b['isOpen']]),300)
origin=int(df.ts.iloc[-1]+300);anchor=float(df.c.iloc[-1]);assert origin*1000<=receipt<=now and 0<=now-origin*1000<300000
f=last_features(df,'M5');print('SHADOW_CANDIDATE actual receipt',receipt,'quote',q['timestamp'],'mid',q['mid'],'issued',datetime.datetime.fromtimestamp(now/1000,datetime.timezone.utc).isoformat(),'close anchor',anchor,'origin',datetime.datetime.fromtimestamp(origin,datetime.timezone.utc).isoformat())
for h in [10,15]:
 path=Path(f'shadow_M5_{h}m.joblib');m=joblib.load(path);end=origin+h*60
 if f is None: print(h,'NO_VALID_PREFIX');continue
 p=int(pred(m,f)[0]);prob=m.predict_proba(f)[0];cp=dict(zip(map(int,m.classes_),map(float,prob)))
 print('SHADOW',h,'direction',p,'conditional binary score',cp,'end',datetime.datetime.fromtimestamp(end,datetime.timezone.utc).isoformat(),'model SHA256',hashlib.sha256(path.read_bytes()).hexdigest())
