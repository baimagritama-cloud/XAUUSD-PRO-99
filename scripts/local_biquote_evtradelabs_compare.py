"""Local-only comparison; no raw data upload or production approval."""
import argparse
import datetime as dt
import gzip
import json
import math
import statistics
import urllib.request

def compare(candidate, reference):
    result = {}
    for side, keys in [('bid', ('o','h','l','c')), ('ask', ('ao','ah','al','ac'))]:
        common = sorted(candidate.keys() & reference.keys())
        if not common:
            raise ValueError('No exact timestamp overlap')
        metrics = {}
        for i, key in enumerate(keys):
            diffs = sorted(abs(float(candidate[t][key])-reference[t][i]) for t in common)
            if not all(math.isfinite(x) for x in diffs):
                raise ValueError('Nonfinite difference')
            metrics[key] = dict(median=statistics.median(diffs), p95=diffs[math.ceil(.95*len(diffs))-1], maximum=max(diffs))
        result[side] = metrics
    return dict(overlap=len(common), candidate_only=len(candidate.keys()-reference.keys()), reference_only=len(reference.keys()-candidate.keys()), metrics=result, production_approved=False)

def main():
    p=argparse.ArgumentParser()
    p.add_argument('candidate', help='Local EVTradeLabs D1 2026 JSON.GZ')
    p.add_argument('--reference', help='Local BiQuote JSON; otherwise fetch public endpoint')
    a=p.parse_args()
    with gzip.open(a.candidate,'rt') as f:
        rows=json.load(f)
    candidate={}
    for row in rows:
        t=row['ts']
        if type(t) is not int: raise ValueError('Noninteger candidate timestamp')
        if t%86400 or t in candidate: raise ValueError('Invalid or duplicate candidate timestamp')
        for keys in [('o','h','l','c'),('ao','ah','al','ac')]:
            o,h,l,c=[float(row[k]) for k in keys]
            if not all(math.isfinite(x) and x>0 for x in (o,h,l,c)) or not l<=min(o,c)<=max(o,c)<=h: raise ValueError('Invalid candidate OHLC')
        candidate[t]=row
    if a.reference:
        with open(a.reference) as f: data=json.load(f)
    else:
        with urllib.request.urlopen('https://biquote.io/api/XAUUSD/ohlc?interval=1d&limit=1000&from=2026-01-01T00%3A00%3A00Z&to=2026-11-23T00%3A00%3A00Z',timeout=30) as f: data=json.load(f)
    if data['symbol'].upper()!='XAUUSD' or data['interval']!='1d': raise ValueError('Unexpected reference')
    if not candidate: raise ValueError('Empty candidate')
    reference={}
    for b in data['bars']:
        if b.get('isOpen') is not False: continue
        date=dt.datetime.fromisoformat(b['openTime'].replace('Z','+00:00'))
        if date.utcoffset()!=dt.timedelta(0): raise ValueError('Non UTC reference')
        if date.microsecond: raise ValueError('Fractional reference timestamp')
        t=int(date.timestamp())
        if t%86400 or t in reference: raise ValueError('Invalid or duplicate reference timestamp')
        o,h,l,c=[float(b[k]) for k in ('open','high','low','close')]
        if not all(math.isfinite(x) and x>0 for x in (o,h,l,c)) or not l<=min(o,c)<=max(o,c)<=h: raise ValueError('Invalid reference OHLC')
        reference[t]=(o,h,l,c)
    result=compare(candidate,reference)
    result['reference_outside_candidate_range']=sum(t<min(candidate) or t>max(candidate) for t in reference)
    result['reference_only_inside_candidate_range']=result['reference_only']-result['reference_outside_candidate_range']
    print(json.dumps(result,indent=2))
if __name__=='__main__':
    main()
