"""Research-only daily M1 probe and complete-bucket aggregation; no raw data export."""
import datetime as dt, urllib.request, json, lzma, struct, statistics, math, collections
UTC=dt.timezone.utc
now=dt.datetime.now(UTC)
def get(url):
    with urllib.request.urlopen(urllib.request.Request(url,headers={"User-Agent":"XAUUSD-PRO-99 research audit"}),timeout=25) as r:
        raw=r.read(8000001)
        if len(raw)>8000000: raise ValueError("response too large")
        return raw
def baseline(interval,step):
    obj=json.loads(get("https://biquote.io/api/XAUUSD/ohlc?interval="+interval+"&limit=1000"))
    if obj["symbol"]!="XAUUSD" or obj["interval"]!=interval:raise ValueError("unexpected envelope")
    result={}
    for b in obj["bars"]:
        if b.get("isOpen") is not False:continue
        t=int(dt.datetime.fromisoformat(b["openTime"].replace("Z","+00:00")).timestamp())
        v=tuple(float(b[k]) for k in ("open","high","low","close"))
        if t%step or t+step>now.timestamp() or not all(math.isfinite(x) and x>0 for x in v) or v[2]>min(v[0],v[3]) or v[1]<max(v[0],v[3]) or t in result:raise ValueError("invalid baseline")
        result[t]=v
    return result
def daily(day):
    url=f"https://datafeed.dukascopy.com/datafeed/XAUUSD/{day.year}/{day.month-1:02d}/{day.day:02d}/BID_candles_min_1.bi5"
    raw=get(url)
    if not raw:raise ValueError("empty file")
    data=lzma.decompress(raw)
    if len(data)%24:raise ValueError("invalid record length")
    origin=int(dt.datetime.combine(day,dt.time(),UTC).timestamp())
    result={}
    for offset,o,c,lo,hi,vol in struct.iter_unpack(">5If",data):
        t=origin+offset
        if offset>=86400 or offset%60 or t in result or not (0<lo<=min(o,c)<=max(o,c)<=hi) or not math.isfinite(vol) or vol<0:raise ValueError("invalid candle")
        if t+60<=now.timestamp():result[t]=tuple(x/1000 for x in (o,hi,lo,c))
    return result
def aggregate(rows,step):
    groups=collections.defaultdict(list)
    for t,v in sorted(rows.items()):groups[t//step*step].append((t,v))
    out={}
    for t,g in groups.items():
        if len(g)!=step//60 or any(ts!=t+i*60 for i,(ts,v) in enumerate(g)):continue
        out[t]=(g[0][1][0],max(v[1] for _,v in g),min(v[2] for _,v in g),g[-1][1][3])
    return out
def probe():
    bases={k:baseline(k,s) for k,s in [("1m",60),("1h",3600)]}
    days=sorted({dt.datetime.fromtimestamp(t,UTC).date() for b in bases.values() for t in b})[-10:]
    rows={};errors={};counts={}
    for day in days:
        try:
            daily_rows=daily(day)
            rows.update(daily_rows);counts[str(day)]=len(daily_rows)
        except Exception as e:errors[str(day)]=str(e)
    report={"daily_counts":counts,"errors":errors,"integration_approved":False,"timeframe_counts":{},"comparison":{}}
    for k,s in [("M1",60),("M2",120),("M3",180),("M5",300),("M15",900),("M30",1800),("H1",3600),("H4",14400),("H8",28800),("H12",43200),("D1",86400)]:
        candidate=aggregate(rows,s)
        report["timeframe_counts"][k]=len(candidate)
        base=bases.get({"M1":"1m","H1":"1h"}.get(k))
        if base is not None:
            overlap=sorted(candidate.keys() & base.keys())
            diffs=[[abs(candidate[t][i]-base[t][i]) for t in overlap] for i in range(4)]
            report["comparison"][k]={"matched":len(overlap),"median_abs_ohlc":[statistics.median(x) if x else None for x in diffs],"max_abs_ohlc":[max(x) if x else None for x in diffs]}
    print(json.dumps(report,indent=2))
    if errors or any(not v["matched"] for v in report["comparison"].values()):raise SystemExit("Probe incomplete")
if __name__=="__main__":probe()
