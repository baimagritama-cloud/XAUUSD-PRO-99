# M5 10-minute quote-displacement correction: prospective research only
31 Dec 2026, 15:58 WIB / 08:58 UTC.

The previous frozen independent M5 opening model's 10-minute direction was
incorrect on all four nonoverlapping receipt-locked outcomes, while 15 minutes
was correct 2/4. In those four events, the 10m decision and early quote
displacement from the previous native close were the same sign. The opposite
direction would have been correct 4/4 in that exploratory subset. The subset
motivates a separate simple hypothesis, NOT an independent accuracy estimate.

Before 09:00, freeze a new model: predict the opposite direction to the initial
receipt-verified quote-mid displacement from the preceding closed native M5
anchor, if the absolute displacement is at least 0.02; otherwise abstain.
Compare on the exact same prior-close anchor and 10-minute endpoint as the
frozen opening model (also record production incumbent if directional).
Require actual lock issued with source-age <=15s and within 30s of aligned
origin. Only use native validated outcomes. No backward prediction, no
training on the four disclosed failures, no alteration of M15/30 or M1,
no APK change or trade gate change. Four local decisions passed; actual
prospective cases are required to evaluate accuracy, coverage and paired gain.
 
Issue helper SHA256 2bae0c204be0da158b4d823dbbd67090bbb0566931131cfc0079b921845c89f5.
Settlement helper SHA256 0933c6522b70a7ab3ba14d799b0751bd46b4ac1ccb6ffd45d1e561fad1b64dc1.

08:36 native settled 08:57:19.653:
M1 prior close reference exact issue-mid 3565.243, bearish candidate and
incumbent both correct, actual close3563.587 (first paired M1 correction 1/1
versus1/1; incumbent strict cumulative3/10). M3 bullish candidate wrong,
O3565.190 H3565.421 L3561.298 C3561.740, incumbent MIXED, research12/22.
08:30 M5 10m bullish wrong actual3560.506;15m bearish correct actual3560.652,
native receipt08:57:19.537. 30m not yet closed at that receipt. 08:30 M15
actual bearish, incumbent MIXED only. Do not treat these as phone/app forecasts.

09:00 aligned capture encountered temporary native REST 503s, all required
responses missing within the 30-second issue window. No new challenger was
issued or backdated. Fresh native 5m and 30m receipts at 09:00:39.464/.510
permitted settlement of the already issued 08:30 lock: 30m bearish correct
(actual close3558.821 vs prior anchor3566.616). Independent cumulative
M5 opening 10m 0/4,15m 2/4,30m 3/3, all incumbent MIXED.
M30 audit-only incumbent bullish incorrect against bearish body
O3566.805 H3567.992 L3555.501 C3558.821; cumulative 1/4.
User informed of small-sample status, no accuracy promotion.

Native retrospective fresh archive, not forecast receipts: unique
M1 775,M5 383,M15 223,M30 207,H1 175,H4 182,D1 499; zero conflicts.
Replay direction hits M1 144/328, M2 49/129, M3 50/109, M5 98/203,
M15 55/113, M30 47/100, H1 26/54, H4 16/42, H8 5/11, H12 2/2,
D1 99/199; W1 withheld. M5 10m 63/114,15m 46/80,30m 24/45.

Recovered source 09:03 aligned M3 lock issued09:03:12.238, bearish,
opening3565.045, incumbent MIXED. 09:03 M1 exact issue-mid anchor3565.329,
opening3565.045, incumbent bullish, frozen correction bearish.
Native receipt09:05:06.930 showed close3564.703, correction correct and
incumbent wrong. Two actual paired correction M1 cases now 2/2 vs 1/2;
incumbent cumulative3/11. Still far too small for production.

09:05 focused M5 fallback successful within strict time. Original frozen
M5 opening expected10m bullish,15m bearish,30m bullish,
anchor3564.851, open3565.091, exact quote MID3564.438.
First new 10m quote-fade lock issued09:05:18.649, bullish, same as base;
incumbent MIXED. Endpoint09:15; no result until native close. 15m and
30m unchanged, expire09:20 and09:35.
 
Additional deduplicated paired-outcome aggregation: three unit tests
cover overlapping intervals, pending reservation and conflict withholding.
Together with four direction tests, 7 passed. No promotion.

09:03 M3 bearish forecast wrong: native 09:06:06.853 receipt O3565.045
H3566.325 L3564.190 C3565.353 actual bullish; original MIXED.
09:06 M3 new bearish forecast issued09:06:10.783; native 09:09:07.461
receipt O3565.291 H3568.951 L3564.827 C3568.032 actual bullish, also wrong;
original MIXED. Frozen candidate now 12/24 =50% (paired 6/11 vs2/11
unchanged), 95% Wilson31.43–68.57%, mean score47.01%, Brier.57991.
This decline confirms that earlier nominal 57% was not stable.
09:05 and 09:06 M1 incumbent unconfirmed, no paired correction emitted.
M5 09:05 research pending 09:15/20/35, not counted. 

## Frozen issue helper
```python
"""Fixed research-only M5 10m fade of first quote displacement from prior closed M5.
Not an Android engine, no backward issue, no modification of 15/30 or BUY/SELL.
"""
import datetime as dt,json,math,sys,time
from pathlib import Path
def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def direction(anchor,mid):
    if not all(math.isfinite(x) and x>0 for x in (anchor,mid)):raise ValueError("bad price")
    return -1 if mid-anchor>=.02 else 1 if anchor-mid>=.02 else 0
def issue(w,now):
    p=json.loads((w/'m5_open_shadow.json').read_text())
    q=json.loads((w/'prospective/quote.json').read_text())
    assert p['scope']=='M5_opening_endpoint_research_only' and q['symbol']=='XAUUSD' and q['marketState']=='open' and not q['stale']
    assert p['quote_mid']==q['mid'] and 0<q['bid']<=q['mid']<=q['ask'] and p['quote_src']==ms(q['timestamp'])
    start=p['origin']*1000
    assert start%300000==0 and start<=ms(p['issued'])<=now<start+30000 and 0<=now-p['quote_src']<=15000
    h=[v for v in p['horizons'] if v['horizon_minutes']==10];assert len(h)==1
    h=h[0];assert h['end']*1000==start+600000 and h['model_sha256']=='1d2df5ce02710af5da67f06331b821a68f18ad3167bf74a554170ff50b0e513d'
    return dict(scope='M5_10m_INITIAL_QUOTE_FADE_RESEARCH',origin=start,end=h['end']*1000,issued=now,quote_src=p['quote_src'],anchor=p['anchor'],quote_mid=p['quote_mid'],opening_print=p['opening_print'],base=h['challenger'],incumbent=h['incumbent'],challenger=direction(p['anchor'],p['quote_mid']),model='M5_QUOTE_FADE_002_V1')
if __name__=='__main__':print(json.dumps(issue(Path(sys.argv[1]),time.time_ns()//1000000),allow_nan=False))
```

## Settlement helper
```python
"""Compare independent M5 fade and frozen opening 10m on the SAME validated outcome."""
import json,sys
from pathlib import Path
from issue_m5_fade import direction
def settle(w,settled):
    v=json.loads((w/'m5_fade_shadow.json').read_text());a=json.loads(settled.read_text())['10']
    assert v['scope']=='M5_10m_INITIAL_QUOTE_FADE_RESEARCH' and v['model']=='M5_QUOTE_FADE_002_V1' and v['origin']<=v['issued']<v['origin']+30000 and 0<=v['issued']-v['quote_src']<=15000
    assert v['origin']==a['origin'] and v['end']==a['end'] and v['anchor']==a['anchor'] and v['base']==a['challenger'] and v['incumbent']==a['incumbent'] and v['challenger']==direction(v['anchor'],v['quote_mid'])
    if a['status']!='settled':return dict(status='pending',**v)
    assert a['receipt']>=v['end']
    return dict(status='settled' if v['challenger'] else 'abstained',**v,actual=a['actual'],actual_close=a['actual_close'],actual_receipt=a['receipt'],base_correct=a['challenger_correct'],incumbent_correct=a['incumbent_correct'],challenger_correct=v['challenger']==a['actual'] if v['challenger'] else None)
if __name__=='__main__':print(json.dumps(settle(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
```

## Deduplicated correction summary
```python
"""Independent forward outcome counts for frozen M1 and M5 corrections.
Only saved timely issued records, exact immutable fields and verified mature outcomes.
"""
import json,sys
from pathlib import Path
from collections import defaultdict
def collect(root,kind):
    rows={}
    lock='m1_reversion_shadow.json' if kind=='M1' else 'm5_fade_shadow.json'
    pattern='settled_m1_reversion_*.json' if kind=='M1' else 'settled_m5_fade_*.json'
    fields=('origin','end','issued','quote_src','anchor','incumbent','challenger','model','scope')
    if kind=='M5':fields+=('base',)
    for p in sorted((root/'freshlock').glob('*/'+lock)):
        try:v=json.loads(p.read_text())
        except ValueError:continue
        if not (all(k in v for k in fields) and 0<=v['issued']-v['origin']<30000 and 0<=v['issued']-v['quote_src']<=15000):continue
        if v['end']-v['origin']!=(60000 if kind=='M1' else 600000):continue
        key=v['origin'];v=dict(v,status='pending')
        if key in rows and any(rows[key].get(k)!=v[k] for k in fields):rows[key]['status']='conflict';continue
        rows[key]=v
        for q in sorted(p.parent.glob(pattern)):
            try:s=json.loads(q.read_text())
            except ValueError:continue
            if any(v[k]!=s.get(k) for k in fields):rows[key]['status']='conflict';break
            if s.get('status') not in ('settled','abstained'):continue
            if s.get('actual_receipt',0)<v['end'] or s.get('actual') not in (-1,0,1):rows[key]['status']='conflict';break
            if s.get('challenger_correct')!=(s['challenger']==s['actual'] if s['challenger'] else None):rows[key]['status']='conflict';break
            if rows[key]['status'] in ('settled','abstained') and any(rows[key].get(k)!=s.get(k) for k in ('actual','actual_close','challenger_correct','incumbent_correct','base_correct')):rows[key]['status']='conflict';break
            rows[key]=s
    return list(rows.values())
def score(rows,kind):
    count=defaultdict(int);end=-1
    for v in sorted(rows,key=lambda x:x['origin']):
        if v['status']=='conflict':count['conflict']+=1;continue
        if not v['challenger']:count['abstained']+=1;continue
        if v['origin']<end:count['overlap_excluded']+=1;continue
        end=v['end']
        if v['status']!='settled':count['pending']+=1;continue
        count['settled']+=1;count['correct']+=int(v['challenger_correct'])
        for k in ('incumbent','base') if kind=='M5' else ('incumbent',):
            if v.get(k):
                count[k+'_paired']+=1;count[k+'_correct']+=int(bool(v[k+'_correct']));count[k+'_challenger_correct']+=int(v['challenger_correct'])
    return dict(count)
if __name__=='__main__':
    print(json.dumps({k:score(collect(Path(sys.argv[1]),k),k) for k in ('M1','M5')},indent=2))
```
