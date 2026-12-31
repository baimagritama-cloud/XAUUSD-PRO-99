"""Settle only an already persisted, pre-outcome M3 research receipt.
Input: shadow receipt, native closed M1 JSON, actual REST receipt timestamp.
No new inference or retroactive lock. Fail closed on revised opening print.
"""
import json,sys,datetime,math
from pathlib import Path
MODEL='f036cf3eaf5acb91b649b972e51426e6e0866cc012a8070651eeb29b460eaeb7'
def stamp(v):
    return int(datetime.datetime.fromisoformat(v).timestamp()*1000)
def settle(lock,data,received):
    origin=int(lock['origin']);end=int(lock['end']);issued=stamp(lock['issued'])
    assert lock['scope']=='M3_next_body_opening_research_only' and lock['model_sha256']==MODEL
    assert origin%180==0 and end==origin+180 and 0<=issued-origin*1000<=30000
    assert origin*1000<=lock['received']<=issued and 0<=issued-lock['quote_src']<=15000
    assert received>=end*1000 and data['symbol']=='XAUUSD' and data['interval']=='1m'
    want={origin+60*k for k in range(3)};rows={}
    for b in data['bars']:
        t=stamp(b['openTime'])//1000
        if t not in want:continue
        assert not b['isOpen'] and (t+60)*1000<=received
        a=tuple(float(b[x]) for x in ('open','high','low','close'))
        assert all(math.isfinite(v) and v>0 for v in a) and a[2]<=min(a[0],a[3])<=max(a[0],a[3])<=a[1]
        assert t not in rows or rows[t]==a,'conflicting duplicate'
        rows[t]=a
    assert set(rows)==want,'incomplete closed outcome'
    o,h,l,c=rows[origin][0],max(a[1] for a in rows.values()),min(a[2] for a in rows.values()),rows[origin+120][3]
    assert abs(o-float(lock['opening_print']))<1e-8,'opening print revised'
    span=h-l;actual=1 if c-o>.1*span else -1 if c-o<-.1*span else 0
    inc,alt=lock['incumbent'],lock['challenger'];assert inc in (-1,0,1) and alt in (-1,0,1)
    return dict(origin=origin,end=end,received=received,open=o,high=h,low=l,close=c,actual=actual,incumbent=inc,challenger=alt,incumbent_correct=(inc==actual if inc else None),challenger_correct=(alt==actual if alt else None),paired=bool(inc and alt))
if __name__=='__main__':
    a,b,c=map(Path,sys.argv[1:]);print(json.dumps(settle(json.loads(a.read_text()),json.loads(b.read_text()),int(c.read_text())),allow_nan=False))
