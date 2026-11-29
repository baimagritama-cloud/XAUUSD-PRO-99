"""Read-only endpoint probe; aggregate statistics only, no raw data redistribution."""
import datetime as dt, urllib.request, json, lzma, struct, statistics, math
UTC=dt.timezone.utc
now=dt.datetime.now(UTC)
def get(url):
    with urllib.request.urlopen(urllib.request.Request(url,headers={"User-Agent":"XAUUSD-PRO-99 research audit"}),timeout=30) as r:
        return r.read(8000000)
def probe():
    report={}
    for interval,step in [("1m",60),("1h",3600)]:
        try:
            obj=json.loads(get("https://biquote.io/api/XAUUSD/ohlc?interval="+interval+"&limit=1000"))
            assert obj["symbol"]=="XAUUSD" and obj["interval"]==interval
            bars={int(dt.datetime.fromisoformat(b["openTime"].replace("Z","+00:00")).timestamp()):float(b["close"]) for b in obj["bars"] if b.get("isOpen") is False}
            if not bars: raise ValueError("empty BiQuote baseline")
            days=sorted({dt.datetime.fromtimestamp(t,UTC).date() for t in bars})[-3:]
            errors=[]; differences=[]; counts=0; gaps=0
            for day in days:
                # Candidate legacy public candle paths; format and scale are hypotheses to test.
                prefix=f"https://datafeed.dukascopy.com/datafeed/XAUUSD/{day.year}/{day.month-1:02d}"
                url=prefix+(f"/{day.day:02d}/BID_candles_min_1.bi5" if step==60 else "/BID_candles_hour_1.bi5")
                try:
                    raw=get(url)
                    if not raw: raise ValueError("empty file")
                    decoded=lzma.decompress(raw)
                    if len(decoded)%24: raise ValueError("unexpected record length")
                    origin=dt.datetime(day.year,day.month,day.day if step==60 else 1,tzinfo=UTC).timestamp()
                    seen=set(); prev=None
                    for offset,o,c,lo,hi,vol in struct.iter_unpack(">5If",decoded):
                        ts=int(origin)+offset
                        if ts%step or ts in seen or not (0<lo<=min(o,c)<=max(o,c)<=hi) or not math.isfinite(vol) or vol<0: raise ValueError("invalid candle")
                        seen.add(ts)
                        if dt.datetime.fromtimestamp(ts,UTC).date()!=day or ts+step>now.timestamp(): continue
                        counts+=1
                        if prev is not None and ts-prev>step:gaps+=1
                        prev=ts
                        if ts in bars and bars[ts]>0:differences.append(abs(c/1000-bars[ts]))
                except Exception as e:errors.append(str(e))
            report[interval]={"candidate_closed":counts,"matched_timestamps":len(differences),"median_absolute_close_difference_scale_1000":statistics.median(differences) if differences else None,"max_absolute_close_difference":max(differences) if differences else None,"gaps":gaps,"errors":errors,"integration_approved":False}
        except Exception as e:report[interval]={"error":str(e),"integration_approved":False}
    print(json.dumps(report,indent=2))
    if any(v.get("errors") or v.get("error") or not v.get("matched_timestamps") for v in report.values()):raise SystemExit("Probe incomplete")
if __name__=="__main__":probe()
