import json, urllib.request, datetime, math, statistics
now=datetime.datetime.now(datetime.timezone.utc).timestamp()
report={}
for interval,seconds,span in [('1m',60,'5d'),('2m',120,'1mo'),('15m',900,'1mo'),('30m',1800,'1mo'),('5m',300,'1mo'),('1h',3600,'1mo'),('1d',86400,'5y'),('1wk',604800,'10y')]:
    try:
        url=f'https://xaus.com/api/v1/chart?symbol=xau&range={span}&interval={interval}'
        with urllib.request.urlopen(urllib.request.Request(url,headers={'Accept':'application/json'}),timeout=25) as response:
            obj=json.load(response)
        rows=obj['points']
        valid=set(); prices={}; invalid=0; duplicates=0; unaligned=0
        for row in rows:
            try:
                t=row['t']; o,h,l,c=(float(row[k]) for k in ('o','h','l','c'))
                if not isinstance(t,int) or not all(math.isfinite(v) and v>0 for v in (o,h,l,c)) or not l<=min(o,c)<=max(o,c)<=h: raise ValueError('invalid OHLC')
                if t+seconds>now: continue
                if seconds<86400 and t%seconds: unaligned+=1; continue
                if t in valid: duplicates+=1
                valid.add(t); prices[t]=(o,h,l,c)
            except (KeyError,ValueError,TypeError): invalid+=1
        comparison={}
        if interval in ('1m','5m','15m','30m','1h'):
            try:
                with urllib.request.urlopen('https://biquote.io/api/XAUUSD/ohlc?interval='+interval+'&limit=1000',timeout=15) as response:
                    baseline=json.load(response)
                if baseline.get('symbol')!='XAUUSD': raise ValueError('unexpected baseline symbol')
                diffs=[]
                for bar in baseline['bars']:
                    if bar.get('isOpen') is not False: continue
                    ts=int(datetime.datetime.fromisoformat(bar['openTime'].replace('Z','+00:00')).timestamp())
                    if ts in prices:
                        vals=tuple(float(bar[k]) for k in ('open','high','low','close'))
                        if all(math.isfinite(v) and v>0 for v in vals): diffs.append([abs(x-y) for x,y in zip(prices[ts],vals)])
                comparison=dict(matched=len(diffs),median_abs_ohlc=[statistics.median(x) for x in zip(*diffs)],max_abs_ohlc=[max(x) for x in zip(*diffs)])
            except Exception as e: comparison=dict(error=str(e))
        report[interval]=dict(comparison=comparison,unaligned=unaligned,alignment_offsets=sorted({t%seconds for t in valid})[:30],gap_count=sum(b-a>seconds for a,b in zip(sorted(valid),sorted(valid)[1:])),count=len(valid),invalid=invalid,duplicates=duplicates,first=min(valid,default=None),last=max(valid,default=None),metadata={k:obj[k] for k in ('symbol','source','ticker','data_state','updated_at') if k in obj},integration_approved=False)
    except Exception as e: report[interval]=dict(error=str(e),integration_approved=False)
print(json.dumps(report,indent=2))
if any('error' in x or x['invalid'] or x['duplicates'] or x['unaligned'] or x['count']<300 for x in report.values()): raise SystemExit('Coverage or response validation incomplete')
