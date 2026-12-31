"""Research-only native settled M5 endpoint audit. Do not score overlapping or unmatched origins twice."""
import datetime as dt, json, math, re, sys
from pathlib import Path

def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def load_native(path,receipt):
 d=json.loads(path.read_text());assert d['symbol']=='XAUUSD' and d['interval']=='5m'
 rows={};conflict=set()
 for b in d['bars']:
  t=ms(b['openTime']);o,h,l,c=map(float,(b['open'],b['high'],b['low'],b['close']))
  if b['isOpen'] or t%300000 or t+300000>receipt or not all(map(math.isfinite,(o,h,l,c))) or not 0<l<=min(o,c)<=max(o,c)<=h:continue
  if t in rows and rows[t]!=(o,h,l,c):conflict.add(t)
  rows[t]=(o,h,l,c)
 for t in conflict:rows.pop(t,None)
 return rows

def settle(work,path,receipt_path):
 text=(work/'incumbent.log').read_text().splitlines();first=text[0].split();assert first[0]=='ISSUE' and first[2]=='QUOTE'
 issue,source=ms(first[1]),ms(first[3]);q=json.loads((work/'prospective/quote.json').read_text());qr=int((work/'prospective/quote.received').read_text());assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and 0<=q['quoteAgeSeconds']<=15
 assert 0<=issue-source<=15000 and ms(q['timestamp'])==source and qr<=issue and q['bid']<=q['mid']<=q['ask'] and float(first[5])==q['mid']
 origin=(issue//300000)*300000;assert 0<=issue-origin<30000
 markers=[ms(l.split()[1]) for l in text if l.startswith("EMITTED ")]
 if markers:assert len(markers)==1 and issue<=markers[0]<origin+30000 and markers[0]-source<=15000
 oldr=int((work/'prospective/5m.received').read_text());assert origin<=oldr<=issue
 old=load_native(work/'prospective/5m.json',oldr);assert origin-300000 in old;anchor=old[origin-300000][3]
 preds={}
 for line in text:
  m=re.match(r'M5_HORIZON (10|15|30) (-?\d) anchor=([\d.]+) cutoff=(\S+) end=(\S+)',line)
  if m:
   h,d,a,start,end=m.groups();h,d=int(h),int(d);assert d in [-1,0,1] and float(a)==anchor and ms(start)==origin and ms(end)==origin+h*60000;preds[h]=d
  m=re.match(r'NEXT_CLOSE M5 (BULLISH|BEARISH|MIXED|DOJI) start=(\S+) end=(\S+)',line)
  if m:
   d,start,end=m.groups();assert ms(start)==origin and ms(end)==origin+300000;preds[5]={'BULLISH':1,'BEARISH':-1}.get(d,0)
 receipt=int(receipt_path.read_text());native=load_native(path,receipt);assert native.get(origin-300000)==old[origin-300000], 'anchor OHLC mismatch'
 results={}
 for h,d in sorted(preds.items()):
  if not d:continue
  end=origin+h*60000
  if receipt<end or any(t not in native for t in range(origin,end,300000)):results[h]={'status':'pending_or_missing'};continue
  c=native[end-300000][3];delta=c-anchor;actual=1 if delta>=.02 else -1 if delta<=-.02 else 0
  results[h]={'status':'settled','anchor':anchor,'actual_close':c,'incumbent':d,'actual_endpoint':actual,'correct':d==actual,'receipt':receipt,'origin':origin,'end':end}
 return results
if __name__=='__main__':print(json.dumps(settle(*map(Path,sys.argv[1:])),indent=2))
