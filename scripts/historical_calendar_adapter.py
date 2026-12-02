"""Explicit provider schedule adapter; no inferred market holidays."""
from datetime import datetime, date, timedelta
from zoneinfo import ZoneInfo
from historical_session_slots import audit_slots

def audit_day(day, zone, windows, observed, evidence, closed=False):
    if not isinstance(evidence,str) or not evidence.strip():
        raise ValueError("schedule evidence required")
    d=date.fromisoformat(day)
    tz=ZoneInfo(zone)
    observed=list(observed)
    def epoch(s):
        x=datetime.fromisoformat(s)
        if x.utcoffset() is None or x.astimezone(tz).replace(tzinfo=None)!=x.replace(tzinfo=None) or x.astimezone(tz).utcoffset()!=x.utcoffset() or x.second or x.microsecond:
            raise ValueError("invalid explicit local time")
        return int(x.timestamp())
    lo=epoch(datetime.combine(d,datetime.min.time(),tz).isoformat())
    hi=epoch(datetime.combine(d+timedelta(days=1),datetime.min.time(),tz).isoformat())
    if any(type(t) is not int or t%60 or not lo<=t<hi for t in observed) or len(set(observed))!=len(observed):
        raise ValueError("invalid observed day")
    if closed:
        if windows: raise ValueError("closed day has windows")
        return {"expected":0,"observed":len(observed),"missing":[],"outside":sorted(observed),"slot_match":not observed,"production_approved":False}
    intervals=[(epoch(a),epoch(b)) for a,b in windows]
    if any(not lo<=a<b<=hi for a,b in intervals): raise ValueError("window outside day")
    return audit_slots(observed,intervals)

if __name__=="__main__":
    assert audit_day("2026-12-25","UTC",[],[],"fixture",True)["slot_match"]
    assert not audit_day("2026-12-25","UTC",[],[1798156800],"fixture",True)["slot_match"]
    for day,a,b,n in [("2026-03-08","01:00:00-05:00","04:00:00-04:00",120),("2026-11-01","00:00:00-04:00","03:00:00-05:00",240)]:
        assert audit_day(day,"America/New_York",[(day+"T"+a,day+"T"+b)],[],"fixture")["expected"]==n
    for windows,evidence in [([], ""),([("2026-03-08T02:00:00-05:00","2026-03-08T04:00:00-04:00")],"fixture")]:
        try: audit_day("2026-03-08","America/New_York",windows,[],evidence)
        except ValueError: continue
        raise AssertionError("invalid schedule accepted")
    print("PASS: 6 calendar adapter checks; synthetic only")
