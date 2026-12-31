"""Bounded observed native minute-candle chart audit, NOT exact expiry/tick-order evidence.
No overlapping chart rows pooled, no target touch registry modified, no guaranteed path.
"""
import json,re,sys,math
from pathlib import Path
from settle_native_scopes import read_rows,ms
SPAN={'M5':5,'M15':15,'H1':60,'H4':240}
def audit(work,actual):
 text=(work/'incumbent.log').read_text().splitlines();f=text[0].split();issue,src,mid=ms(f[1]),ms(f[3]),float(f[5]);markers=[ms(l.split()[1]) for l in text if l.startswith('EMITTED ')];assert len(markers)==1 and 0<=issue-src<=15000 and issue<=markers[0] and markers[0]-src<=15000
 old=work/'prospective';q=json.loads((old/'quote.json').read_text());qr=int((old/'quote.received').read_text());assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask'] and q['mid']==mid and min(ms(q['timestamp']),qr)==src and qr<=issue and 0<=issue-ms(q['timestamp'])<=15000
 r,rows=read_rows(actual,'1m',1);results={}
 for l in text:
  m=re.fullmatch(r'CHART_READING (\w+) (BULLISH|BEARISH) anchor=([\d.]+) target=(\S+) issue=(\S+) anchorAt=(\S+) expires=(\S+) model=(\S+)',l)
  if not m:continue
  tf,side,a,p,start,ar,end,model=m.groups()
  if tf not in SPAN:continue
  a,p,start,ar,end=float(a),float(p),ms(start),ms(ar),ms(end);d=1 if side=='BULLISH' else -1
  assert start==issue and a==mid and ar==src and end-start==SPAN[tf]*60000
  row=dict(scope=tf,model=model,issue=issue,expiry=end,anchor=a,side=side,status='pending_or_missing',kind='observed_enclosing_minute_range_only')
  results[tf]=row
  bucket=end//60000*60000
  if r<bucket+60000 or bucket not in rows:continue
  _,hi,lo,_=rows[bucket];bound=1 if lo-a>=.02 else -1 if a-hi>=.02 else 0
  inner=[rows.get(t) for t in range((start+59999)//60000*60000,bucket,60000)]
  valid_target=math.isfinite(p) and (p-a)*d>=.02
  interior_hit=any(v is not None and (v[1]>=p if d>0 else v[2]<=p) for v in inner) if valid_target else None
  row.update(status='range_observed',receipt=r,enclosing_minute_low=lo,enclosing_minute_high=hi,bound='positive' if bound>0 else 'negative' if bound<0 else 'indeterminate',direction_consistent_with_bound=(bound==d if bound else None),target=p if valid_target else None,fully_contained_minutes=len(inner),interior_complete=all(v is not None for v in inner),interior_ohlc_cross=interior_hit)
 return results
if __name__=='__main__':print(json.dumps(audit(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
