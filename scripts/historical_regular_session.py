import gzip,json,datetime as d,sys,hashlib
from zoneinfo import ZoneInfo
from collections import Counter

def regular(t):
    x=d.datetime.fromtimestamp(t,ZoneInfo('America/New_York'))
    w,h=x.weekday(),x.hour
    return (w==6 and h>=18) or (w<4 and h!=17) or (w==4 and h<17)

def missing_intervals(minutes):
    """Exact half-open UTC intervals; never infer a holiday from a gap."""
    result=[]
    for t in sorted(set(minutes)):
        if result and result[-1][1]==t:
            result[-1][1]=t+60
        else:
            result.append([t,t+60])
    return [dict(start_utc=d.datetime.fromtimestamp(a,d.timezone.utc).isoformat(),
                 end_utc_exclusive=d.datetime.fromtimestamp(b,d.timezone.utc).isoformat(),
                 minutes=(b-a)//60, classification='UNRESOLVED') for a,b in result]

def audit(path):
    with gzip.open(path,'rt') as f: rows=json.load(f)
    ts=[r['ts'] for r in rows]
    if not ts or any(type(t) is not int or t%60 for t in ts) or len(set(ts))!=len(ts): raise ValueError('invalid minutes')
    actual=set(ts)
    expected={t for t in range(min(ts),max(ts)+60,60) if regular(t)}
    missing=expected-actual; outside=actual-expected
    day=lambda t:d.datetime.fromtimestamp(t,d.timezone.utc).date().isoformat()
    with open(path,'rb') as f: digest=hashlib.file_digest(f,'sha256').hexdigest()
    return dict(rows=len(ts),expected_regular=len(expected),matched=len(actual&expected),missing_regular=len(missing),outside_regular=len(outside),missing_days=len(set(map(day,missing))),largest_missing_days=Counter(map(day,missing)).most_common(10),sha256=digest,missing_intervals=missing_intervals(missing),production_approved=False)

if __name__=='__main__':
    if sys.argv[1]=='--gap-test':
        assert missing_intervals([])==[]
        x=missing_intervals([180,60,120,300,60])
        assert [r['minutes'] for r in x]==[3,1]
        assert x[0]['start_utc']=='1970-01-01T00:01:00+00:00'
        assert x[0]['end_utc_exclusive']=='1970-01-01T00:04:00+00:00'
        assert all(r['classification']=='UNRESOLVED' for r in x)
        print('PASS: exact gap interval boundaries, separation and unresolved classification')
    elif sys.argv[1]=='--self-test':
        for s,want in [('2026-01-04T22:59:00+00:00',False),('2026-01-04T23:00:00+00:00',True),('2026-07-05T22:00:00+00:00',True),('2026-07-03T21:00:00+00:00',False),('2026-07-06T21:00:00+00:00',False),('2026-07-06T22:00:00+00:00',True)]:
            assert regular(int(d.datetime.fromisoformat(s).timestamp()))==want,s
        print('PASS: 6 regular session boundary checks')
    else: print(json.dumps(audit(sys.argv[1]),indent=2))
