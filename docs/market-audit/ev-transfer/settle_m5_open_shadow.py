"""Settle frozen M5 opening research-only native endpoints. No retroactive issue."""
import sys,json,math,re
from pathlib import Path
# Local workspace, or repository docs/market-audit sibling.
folder=Path(__file__).parent.parent
sys.path.insert(0,str(folder/'freshlock' if (folder/'freshlock').exists() else folder))
from settle_m5_endpoints import load_native,ms
DIGESTS={10:'1d2df5ce02710af5da67f06331b821a68f18ad3167bf74a554170ff50b0e513d',15:'3418716ec1f7a4d97d82ebcba5ffa189636b964849870542a44760918c58a33a',30:'f66d766301f2cbf26f8c52a16f4b2fedf0e59abe8914e64516638fe42e5b52cf'}
def settle(work,actual,receipt_path):
 lock=json.loads((work/'m5_open_shadow.json').read_text());assert lock['scope']=='M5_opening_endpoint_research_only';origin=int(lock['origin'])*1000;issued=ms(lock['issued']);src=int(lock['quote_src']);assert origin%300000==0 and 0<=issued-origin<30000 and 0<=issued-src<=15000
 old=work/'prospective';q=json.loads((old/'quote.json').read_text());qr=int((old/'quote.received').read_text());assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and 0<=q['quoteAgeSeconds']<=15 and 0<q['bid']<=q['mid']<=q['ask'] and q['mid']==lock['quote_mid'] and ms(q['timestamp'])==src and src<=qr<=issued
 oldr=int((old/'5m.received').read_text());r1=int((old/'1m.received').read_text());assert r1==lock['received1m'] and oldr==lock['received5m'] and origin<=oldr<=issued and origin<=r1<=issued
 prior=load_native(old/'5m.json',oldr);assert origin-300000 in prior and prior[origin-300000][3]==lock['anchor']
 for interval in ['1m','5m']:
  data=json.loads((old/(interval+'.json')).read_text());assert data['symbol']=='XAUUSD' and data['interval']==interval
  opening=[b['open'] for b in data['bars'] if b['isOpen'] and ms(b['openTime'])==origin];assert opening==[lock['opening_print']]
 nowr=int(receipt_path.read_text());native=load_native(actual,nowr);assert native.get(origin-300000)==prior[origin-300000]
 lines=(work/'incumbent.log').read_text().splitlines();results={}
 for x in lock['horizons']:
  h=int(x['horizon_minutes']);assert h in DIGESTS and x['model_sha256']==DIGESTS[h] and h not in results and x['end']*1000==origin+h*60000
  inc,alt=x['incumbent'],x['challenger'];assert inc in [-1,0,1] and alt in [-1,0,1];assert any(re.match(fr'M5_HORIZON {h} {inc} anchor={lock["anchor"]} cutoff=',l) for l in lines)
  row=dict(origin=origin,end=x['end']*1000,anchor=lock['anchor'],incumbent=inc,challenger=alt,paired=bool(inc and alt),status='pending_or_missing');results[h]=row
  if nowr<row['end'] or any(t not in native for t in range(origin,row['end'],300000)):continue
  if native[origin][0]!=lock['opening_print']:continue
  c=native[row['end']-300000][3];delta=c-lock['anchor'];y=1 if delta>=.02 else -1 if delta<=-.02 else 0
  row.update(status='settled',actual_close=c,actual=y,incumbent_correct=inc==y if inc else None,challenger_correct=alt==y if alt else None,receipt=nowr)
 return results
if __name__=='__main__':print(json.dumps(settle(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
