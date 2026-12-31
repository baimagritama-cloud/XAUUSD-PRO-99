"""Combine only authorized native BiQuote closed captures with actual receipt times.
No forward fill, no EV source merge, no conflicting duplicate OHLC acceptance."""
import json,datetime,sys,math
from pathlib import Path
out=Path(sys.argv[1]);out.mkdir(parents=True,exist_ok=True);(out/'raw').mkdir(exist_ok=True)
sources=[Path(p) for p in sys.argv[2:]]
spec={'1m':('M1',1),'5m':('M5',5),'15m':('M15',15),'30m':('M30',30),'1h':('H1',60),'4h':('H4',240),'1d':('D1',1440)}
with open(out/'bars.tsv','w') as f:
 for interval,(tf,minutes) in spec.items():
  seen={};bad=set();alln=0
  for src in sources:
   p=src/(interval+'.json');rp=src/(interval+'.received')
   if not p.exists() or not rp.exists():continue
   try:r=int(rp.read_text());d=json.loads(p.read_text())
   except (ValueError,OSError):continue
   if d.get('symbol')!='XAUUSD' or d.get('interval')!=interval:continue
   for b in d['bars']:
    if b['isOpen']:continue
    t=int(datetime.datetime.fromisoformat(b['openTime']).timestamp()*1000);tclose=t+minutes*60_000
    k=tuple(b[x] for x in ('open','high','low','close'))
    if tclose>r or t%(minutes*60_000) or not all(math.isfinite(x) for x in k) or not(0<b['low']<=min(b['open'],b['close'])<=max(b['open'],b['close'])<=b['high']):continue
    if t in seen and k!=seen[t][0]:bad.add(t)
    if t not in seen or r<seen[t][2]:seen[t]=(k,b,r)
    alln+=1
  rows=[]
  for t,(k,b,r) in sorted(seen.items()):
   if t in bad:continue
   f.write('\t'.join(map(str,[tf,t,*k,b['volume'],b['tickVolume'],'false',r]))+'\n')
   rows.append(b)
  json.dump(dict(symbol='XAUUSD',interval=interval,bars=rows),open(out/'raw'/(interval+'.json'),'w'))
  print(tf,'valid unique',len(rows),'conflicts',len(bad),'closed observations',alln)
