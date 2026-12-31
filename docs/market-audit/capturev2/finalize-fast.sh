python - <<'PY'
import json,datetime,subprocess,os
q=json.load(open('prospective/quote.json'));r=int(open('prospective/quote.received').read());ts=min(r,int(datetime.datetime.fromisoformat(q['timestamp']).timestamp()*1000))
assert q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale'] and 0<=q['quoteAgeSeconds']<=15 and q['ask']>=q['bid']>0 and q['mid']>0
with open('prospective/bars.tsv','w') as o:
 for t,i in [('M1','1m'),('M5','5m'),('M15','15m'),('M30','30m'),('H1','1h'),('H4','4h'),('D1','1d')]:
  if not os.path.isfile('prospective/'+i+'.received'):continue
  r=int(open('prospective/'+i+'.received').read());d=json.load(open('prospective/'+i+'.json'));assert d['symbol']=='XAUUSD' and d['interval']==i
  for b in d['bars']:
   t0=int(datetime.datetime.fromisoformat(b['openTime']).timestamp()*1000)
   o.write('\t'.join(map(str,[t,t0,b['open'],b['high'],b['low'],b['close'],b['volume'],b['tickVolume'],str(b['isOpen']).lower(),r]))+'\n')
subprocess.run(['java','-cp','capture_classes:classes','com.xauusdpro99.data.prediction.LiveLock',str(q['mid']),str(ts)],check=True)
PY
