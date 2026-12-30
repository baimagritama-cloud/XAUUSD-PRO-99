#!/bin/bash
set -euo pipefail
mkdir -p prospective
rm -f prospective/*.received prospective/*.json
for i in 1m 5m 15m 30m 1h 4h 1d; do (curl -fsS --max-time 15 -o prospective/$i.json "https://biquote.io/api/XAUUSD/ohlc?interval=$i&limit=1000" && date -u +%s%3N > prospective/$i.received)& done; wait
for i in 1m 5m 15m 30m 1h 4h 1d; do test -s "prospective/$i.received"; done
curl -fsS --max-time 15 -o prospective/quote.json "https://biquote.io/api/XAUUSD?allowStale=false"; date -u +%s%3N > prospective/quote.received
python - <<'PY'
import json,datetime,subprocess
q=json.load(open('prospective/quote.json'));r=int(open('prospective/quote.received').read());ts=min(r,int(datetime.datetime.fromisoformat(q['timestamp']).timestamp()*1000))
assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and 0<=q['quoteAgeSeconds']<=15 and q['ask']>=q['bid']>0 and q['mid']>0
with open('prospective/bars.tsv','w') as o:
 for t,i in [('M1','1m'),('M5','5m'),('M15','15m'),('M30','30m'),('H1','1h'),('H4','4h'),('D1','1d')]:
  r=int(open('prospective/'+i+'.received').read());d=json.load(open('prospective/'+i+'.json'));assert d['symbol']=='XAUUSD' and d['interval']==i
  for b in d['bars']:
   t0=int(datetime.datetime.fromisoformat(b['openTime']).timestamp()*1000)
   o.write('\t'.join(map(str,[t,t0,b['open'],b['high'],b['low'],b['close'],b['volume'],b['tickVolume'],str(b['isOpen']).lower(),r]))+'\n')
subprocess.run(['java','-cp','classes','com.xauusdpro99.data.prediction.LiveLock',str(q['mid']),str(ts)],check=True)
PY
