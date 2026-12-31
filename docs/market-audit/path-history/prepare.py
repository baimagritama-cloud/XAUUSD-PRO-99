"""Extract only closed M1 data from authorized archive/capture. Validate exact UTC minute and price geometry, reject duplicates with conflicting OHLC."""
import sys,pathlib,zipfile,gzip,json,datetime,math,csv
from collections import Counter
zipname,native=sys.argv[1:3]
# Optional direct native coarser candles for BiQuote historical context.
for interval in ('5m','15m','30m','1h','4h'):
    q=pathlib.Path(native).parent/(interval+'.json')
    if not q.exists():continue
    rows=[]
    for b in json.load(open(q))['bars']:
        if b['isOpen']:continue
        t=int(datetime.datetime.fromisoformat(b['openTime']).timestamp());v=[float(b[k]) for k in ('open','high','low','close')]
        if all(math.isfinite(x) and x>0 for x in v) and v[1]>=max(v) and v[2]<=min(v): rows.append((t,*v))
    rows=sorted(rows)
    assert len({r[0] for r in rows})==len(rows)
    with open('BQ_'+interval+'.tsv','w') as f:
        for r in rows:f.write('\t'.join(map(str,r))+'\n')
for label,data in [('EV',json.loads(gzip.decompress(zipfile.ZipFile(zipname).read('60-2026.json.gz')))),('BQ', [dict(ts=int(datetime.datetime.fromisoformat(b['openTime']).timestamp()),o=b['open'],h=b['high'],l=b['low'],c=b['close']) for b in json.load(open(native))['bars'] if not b['isOpen']])]:
    d={};bad=set()
    for b in data:
        t=b['ts'];o,h,l,c=[float(b[k]) for k in ('o','h','l','c')]
        if t<=0 or t%60 or not all(math.isfinite(x) and x>0 for x in (o,h,l,c)) or h<max(o,l,c) or l>min(o,h,c):continue
        tup=(o,h,l,c)
        if t in d and d[t]!=tup:bad.add(t)
        d[t]=tup
    d={t:v for t,v in d.items() if t not in bad}
    with open(label+'.tsv','w') as f:
        for t in sorted(d):f.write(f'{t}\t'+'\t'.join(map(str,d[t]))+'\n')
    print(label,'valid_closed',len(d),'conflict',len(bad))
