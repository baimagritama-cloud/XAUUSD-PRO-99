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

def coverage(candidate, reference, seconds):
    if not candidate or not reference:
        raise ValueError('Empty input')
    union = sorted(candidate.keys() | reference.keys())
    gaps = [(a,b,(b-a)//seconds-1) for a,b in zip(union,union[1:]) if b-a>seconds]
    return dict(candidate_last=max(candidate), reference_first=min(reference),
                exact_overlap=len(candidate.keys() & reference.keys()),
                bridge_missing_slots=max(0,(min(reference)-max(candidate))//seconds-1),
                union_gap_count=len(gaps), union_missing_slots=sum(g[2] for g in gaps),
                calendar_verified=False, production_approved=False)

def main():
    p=argparse.ArgumentParser()
    p.add_argument('candidate', help='Local EVTradeLabs D1 2026 JSON.GZ')
    p.add_argument('--reference', help='Local BiQuote JSON; otherwise fetch public endpoint')
    p.add_argument('--interval', choices=['1d','15m'], default='1d')
    a=p.parse_args()
    seconds={'1d':86400,'15m':900}[a.interval]
    now=dt.datetime.now(dt.timezone.utc).timestamp()
    if a.interval=='15m' and not a.reference: p.error('M15 requires local reference JSON')
    with gzip.open(a.candidate,'rt') as f:
        rows=json.load(f)
    candidate={}
    for row in rows:
        t=row['ts']
        if type(t) is not int: raise ValueError('Noninteger candidate timestamp')
        if t%seconds or t+seconds>now or t in candidate: raise ValueError('Invalid or duplicate candidate timestamp')
        for keys in [('o','h','l','c'),('ao','ah','al','ac')]:
            o,h,l,c=[float(row[k]) for k in keys]
            if not all(math.isfinite(x) and x>0 for x in (o,h,l,c)) or not l<=min(o,c)<=max(o,c)<=h: raise ValueError('Invalid candidate OHLC')
        candidate[t]=row
    if a.reference:
        with open(a.reference) as f: data=json.load(f)
    else:
        with urllib.request.urlopen('https://biquote.io/api/XAUUSD/ohlc?interval=1d&limit=1000&from=2026-01-01T00%3A00%3A00Z&to=2026-11-23T00%3A00%3A00Z',timeout=30) as f: data=json.load(f)
    if data['symbol'].upper()!='XAUUSD' or data['interval']!=a.interval: raise ValueError('Unexpected reference')
    if not candidate: raise ValueError('Empty candidate')
    reference={}
    for b in data['bars']:
        if b.get('isOpen') is not False: continue
        date=dt.datetime.fromisoformat(b['openTime'].replace('Z','+00:00'))
        if date.utcoffset()!=dt.timedelta(0): raise ValueError('Non UTC reference')
        if date.microsecond: raise ValueError('Fractional reference timestamp')
        t=int(date.timestamp())
        if t%seconds or t+seconds>now or t in reference: raise ValueError('Invalid or duplicate reference timestamp')
        o,h,l,c=[float(b[k]) for k in ('open','high','low','close')]
        if not all(math.isfinite(x) and x>0 for x in (o,h,l,c)) or not l<=min(o,c)<=max(o,c)<=h: raise ValueError('Invalid reference OHLC')
        reference[t]=(o,h,l,c)
    result=coverage(candidate,reference,seconds)
    if result['exact_overlap']: result.update(compare(candidate,reference))
    else: result['metrics']=None
    result['reference_only']=len(reference.keys()-candidate.keys())
    result['reference_outside_candidate_range']=sum(t<min(candidate) or t>max(candidate) for t in reference)
    result['reference_only_inside_candidate_range']=result['reference_only']-result['reference_outside_candidate_range']
    print(json.dumps(result,indent=2))
    if not result['exact_overlap'] or result['bridge_missing_slots']: raise SystemExit(2)
if __name__=='__main__':
    main()
