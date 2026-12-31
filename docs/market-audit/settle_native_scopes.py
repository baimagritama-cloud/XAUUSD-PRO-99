"""Research-only audit of persisted strict LIVE locks using native closed outcomes.
Separate body and M1 issue-mid endpoints; missing/neutral/late scopes aren't hits.
Never score a duplicate origin or pool audit-only and production separately.
"""
import datetime as dt, json, math, re,sys
from pathlib import Path

SPECS={'M1':('1m',1,1),'M2':('1m',1,2),'M3':('1m',1,3),'M5':('5m',5,5),'M15':('15m',15,15),'M30':('30m',30,30),'H1':('1h',60,60),'H4':('4h',240,240),'H8':('4h',240,480),'H12':('4h',240,720),'D1':('1d',1440,1440)}
def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def read_rows(folder,interval,minutes):
 r=int((folder/(interval+'.received')).read_text());d=json.loads((folder/(interval+'.json')).read_text());assert d['symbol']=='XAUUSD' and d['interval']==interval
 rows={};conf=set();step=minutes*60000
 for b in d['bars']:
  t=ms(b['openTime']);v=tuple(float(b[k]) for k in ('open','high','low','close'))
  if b['isOpen'] or t%step or t+step>r or not all(map(math.isfinite,v)) or not 0<v[2]<=min(v[0],v[3])<=max(v[0],v[3])<=v[1]:continue
  if t in rows and rows[t]!=v:conf.add(t)
  rows[t]=v
 for t in conf:rows.pop(t,None)
 return r,rows

def aggregate(rows,start,end,step):
 a=[rows.get(t) for t in range(start,end,step)]
 if not a or any(x is None for x in a):return None
 return a[0][0],max(x[1] for x in a),min(x[2] for x in a),a[-1][3]

def settle(work,actual):
 text=(work/'incumbent.log').read_text().splitlines();f=text[0].split();assert f[0]=='ISSUE' and f[2]=='QUOTE' and f[4]=='MID';issue,src,mid=ms(f[1]),ms(f[3]),float(f[5]);old=work/'prospective';q=json.loads((old/'quote.json').read_text());qr=int((old/'quote.received').read_text())
 assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask'] and q['mid']==mid
 assert min(ms(q['timestamp']),qr)==src and qr<=issue and 0<=issue-src<=15000 and 0<=issue-ms(q['timestamp'])<=15000
 markers=[ms(l.split()[1]) for l in text if l.startswith("EMITTED ")]
 if markers:assert len(markers)==1 and issue<=markers[0] and markers[0]-src<=15000
 results={}
 for line in text:
  m=re.fullmatch(r'(NEXT_CLOSE|AUDIT_NEXT_CLOSE) (\w+) (BULLISH|BEARISH|DOJI|MIXED) start=(\S+) end=(\S+) model=(\S+)',line)
  anchor=None
  if m:kind,tf,d,start,end,model=m.groups();start,end=ms(start),ms(end)
  else:
   m=re.fullmatch(r'M1 EVALUATED (bullish|bearish|BULLISH|BEARISH) anchor=([\d.]+) end=(\S+) model=(\S+)',line)
   if not m:continue
   d,anchor,end,model=m.groups();tf='M1';kind='ISSUE_MID';end=ms(end);start=end-60000;anchor=float(anchor);assert anchor==mid;d=d.upper()
  if tf not in SPECS:continue
  interval,base,span=SPECS[tf];step,period=base*60000,span*60000
  if start%period or end!=start+period or not 0<=issue-start<30000 or (markers and not 0<=markers[0]-start<30000):continue
  assert tf not in results,'duplicate forecast scope'
  direction={'BULLISH':1,'BEARISH':-1}.get(d,0)
  result=dict(scope=tf,kind=kind,start=start,end=end,model=model,direction=direction,status='pending_or_missing');results[tf]=result
  if not (actual/(interval+'.received')).exists():continue
  r,native=read_rows(actual,interval,base);or_,prior=read_rows(old,interval,base);assert start<=or_<=issue
  p0=aggregate(prior,start-period,start,step);p1=aggregate(native,start-period,start,step)
  if p0 is None or p1!=p0 or any(prior.get(t)!=native.get(t) for t in range(start-period,start,step)) or r<end:continue
  outcome=aggregate(native,start,end,step)
  if outcome is None:continue
  o,h,l,c=outcome
  # Validate the already observed opening of any native partial outcome, if present.
  original=json.loads((old/(interval+'.json')).read_text())
  prints={float(b['open']) for b in original['bars'] if ms(b['openTime'])==start}
  if prints and prints!={o}:continue
  if anchor is None:
   delta=c-o;actual_d=1 if delta>.1*(h-l) else -1 if delta<-.1*(h-l) else 0
  else:
   delta=c-anchor;actual_d=1 if delta>=.02 else -1 if delta<=-.02 else 0
  result.update(status='settled' if direction else 'abstained',actual=actual_d,correct=direction==actual_d if direction else None,receipt=r,ohlc=outcome,anchor=anchor)
 return results
if __name__=='__main__':print(json.dumps(settle(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
