#!/usr/bin/env python3
"""Read-only BiQuote XAUUSD native depth/bridge audit. No raw price output."""
import collections
import datetime as dt
import json
import math
import pathlib
import urllib.parse
import urllib.request
import concurrent.futures

BASE="https://biquote.io/api/XAUUSD/ohlc"
NATIVE={"M1":("1m",60),"M5":("5m",300),"M15":("15m",900),"M30":("30m",1800),
        "H1":("1h",3600),"H4":("4h",14400),"D1":("1d",86400)}
UTC=dt.timezone.utc
CUTOFF=int(dt.datetime(2026,12,2,tzinfo=UTC).timestamp())
NOW=int(dt.datetime.now(UTC).timestamp())
def stamp(t):
    return dt.datetime.fromtimestamp(t,UTC).isoformat() if t is not None else None
def get(tf):
    interval,sec=NATIVE[tf]
    params={"interval":interval,"limit":1000}
    url=BASE+"?"+urllib.parse.urlencode(params)
    with urllib.request.urlopen(urllib.request.Request(url,headers={"Accept":"application/json","User-Agent":"XAUUSD-PRO-99-native-audit/1.0"}),timeout=25) as response:
        payload=json.load(response)
    if payload.get("symbol","").upper()!="XAUUSD" or payload.get("interval")!=interval or not isinstance(payload.get("bars"),list):
        raise ValueError("Unexpected symbol/interval envelope")
    valid=set()
    rejected=duplicates=unclosed=0
    for bar in payload["bars"]:
        try:
            if type(bar["isOpen"]) is not bool:raise ValueError()
            if bar["isOpen"]:unclosed+=1;continue
            t=dt.datetime.fromisoformat(bar["openTime"].replace("Z","+00:00"))
            if t.tzinfo is None or t.microsecond:raise ValueError()
            ts=int(t.timestamp())
            o,h,l,c=(float(bar[k]) for k in ("open","high","low","close"))
            if ts<=0 or ts%sec or ts+sec>NOW or not all(math.isfinite(x) and x>0 for x in (o,h,l,c)) or not l<=min(o,c)<=max(o,c)<=h:
                raise ValueError()
            if ts in valid:duplicates+=1;continue
            valid.add(ts)
        except (KeyError,ValueError,TypeError,OverflowError):rejected+=1
    return sorted(valid),{"received":len(payload["bars"]),"rejected":rejected,"duplicates":duplicates,"unclosed":unclosed}
def summarize(tf,rows,sec,extra):
    later=[x for x in rows if x>=CUTOFF]
    missing=sum((b-a-1)//sec for a,b in zip(rows,rows[1:]) if b-a>sec)
    return dict(tf=tf,closed=len(rows),capped=min(300,len(rows)),first=stamp(rows[0] if rows else None),
                last=stamp(rows[-1] if rows else None),since_dec2_count=len(later),
                first_since_dec2=stamp(later[0] if later else None),
                nominal_slots_before_first_since_dec2=(later[0]-CUTOFF)//sec if later else None,
                nominal_internal_missing_slots=missing,**extra)
def derive(rows,sec,target):
    have=set(rows);return [t for t in rows if t%target==0 and all(t+i in have for i in range(0,target,sec)) and t+target<=NOW]
def main():
    rows={};report={};errors={}
    # Independent endpoints; conservative small parallelism, no retry storm.
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        futures={pool.submit(get,tf):tf for tf in NATIVE}
        for f in concurrent.futures.as_completed(futures):
            tf=futures[f]
            try:
                rows[tf],meta=f.result();report[tf]=summarize(tf,rows[tf],NATIVE[tf][1],meta)
            except Exception as exc:
                errors[tf]=type(exc).__name__;rows[tf]=[]
                report[tf]=summarize(tf,[],NATIVE[tf][1],{"error":type(exc).__name__})
    for tf,base,sec,target in (("M2","M1",60,120),("M3","M1",60,180),("H8","H4",14400,28800),("H12","H4",14400,43200)):
        report[tf]=summarize(tf,derive(rows[base],sec,target),target,{"base":base,"status":"COMPLETE_UTC_BUCKETS_ONLY"})
    d1=set(rows["D1"]);week=604800;day=86400
    w=[t for t in rows["D1"] if (t+4*day)%week==0 and t+week<=NOW and t+6*day not in d1 and all(t+i*day in d1 for i in range(6))]
    report["W1"]=summarize("W1",w,week,{"status":"NOMINAL_SUNDAY_FRIDAY_UNVERIFIED"})
    total=sum(x["capped"] for x in report.values())
    result={"observed_utc":stamp(NOW),"source":"BiQuote REST MID; one rolling response per native TF","native_errors":errors,
            "counts":report,"capped_total":total,"deficit":3600-total,
            "capacity_status":"COUNT_MET_ONLY" if total==3600 else "CAPACITY_NOT_MET",
            "gap_status":"NOMINAL_SLOTS_UNCLASSIFIED","raw_prices_exported":False,"production_database_updated":False}
    out=pathlib.Path("artifacts/native-bridge");out.mkdir(parents=True,exist_ok=True)
    (out/"native-bridge-summary.json").write_text(json.dumps(result,indent=2),encoding="utf-8")
    print("NATIVE_BRIDGE_AUDIT",json.dumps(result,sort_keys=True))
    # An unavailable endpoint is a failed retrieval, not capacity acceptance.
    if errors or any(not rows[tf] for tf in NATIVE):raise SystemExit(1)
if __name__=="__main__":main()
