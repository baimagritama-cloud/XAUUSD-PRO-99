import json, urllib.request, datetime, math
now=datetime.datetime.now(datetime.timezone.utc).timestamp()
report={}
for interval,seconds,span in [('1m',60,'5d'),('2m',120,'1mo'),('15m',900,'1mo'),('30m',1800,'1mo'),('5m',300,'1mo'),('1h',3600,'1mo'),('1d',86400,'5y'),('1wk',604800,'10y')]:
    try:
        url=f'https://xaus.com/api/v1/chart?symbol=xau&range={span}&interval={interval}'
        with urllib.request.urlopen(urllib.request.Request(url,headers={'Accept':'application/json'}),timeout=25) as response:
            obj=json.load(response)
        rows=obj['points']
        valid=set(); invalid=0; duplicates=0
        for row in rows:
            try:
                t=row['t']; o,h,l,c=(float(row[k]) for k in ('o','h','l','c'))
                if not isinstance(t,int) or not all(math.isfinite(v) and v>0 for v in (o,h,l,c)) or not l<=min(o,c)<=max(o,c)<=h: raise ValueError('invalid OHLC')
                if t+seconds>now: continue
                if t in valid: duplicates+=1
                valid.add(t)
            except (KeyError,ValueError,TypeError): invalid+=1
        report[interval]=dict(alignment_offsets=sorted({t%seconds for t in valid})[:30],gap_count=sum(b-a>seconds for a,b in zip(sorted(valid),sorted(valid)[1:])),count=len(valid),invalid=invalid,duplicates=duplicates,first=min(valid,default=None),last=max(valid,default=None),metadata={k:obj[k] for k in ('symbol','source','ticker','data_state','updated_at') if k in obj},integration_approved=False)
    except Exception as e: report[interval]=dict(error=str(e),integration_approved=False)
print(json.dumps(report,indent=2))
if any('error' in x or x['invalid'] or x['duplicates'] or x['count']<300 for x in report.values()): raise SystemExit('Coverage or response validation incomplete')
