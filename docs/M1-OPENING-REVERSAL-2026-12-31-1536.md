# M1 issue-mid error audit and frozen opening-reversion research (31 Dec 2026)
 
Scope: host-only actual BiQuote receipt-locked M1 prediction, not candle-body
classification, an APK release, an entry instruction, or guaranteed probability.
 
Nine independent original strict locks through 07:51 UTC were resolved from
native closed M1 receipts; the production rule was correct 2/9. All nine had
exactly one observed partial opening matching subsequent native closed opening.
One outcome had a body sign different from price movement after the issue-mid
anchor. Six of nine reversed their opening-to-issue movement; three continued.
The latter counts are exploratory on the same nine examples, not out-of-sample
evidence of a better model.
 
Freeze one simple challenger before new 08:30 and 08:33 UTC locks: if the
receipt-verified open-to-issue-mid difference is at least 0.02, predict the
opposite direction; otherwise abstain. The incumbent must have issued a
direction at the same exact quote anchor. Use strict receipt/source age <=15s,
emission within the first 30 seconds, native opening verification and the
exact original M1 expiry. Same anchor and actual evaluation as incumbent.
No retrospective reissued predictions, no model tuning after the test,
no live application change, no BUY/SELL gate change. Four decision tests pass.
 
Frozen issue helper SHA-256 79806c97562e4b049a236a372ffd1d4f0295c31135f93c76ece65fd7ab906315.
Settlement helper SHA-256 b5cb3d6972112862ed12ece1af4eaa0ea752c414733b749417013a2cc91889f7.
 
Prior M5 07:30 UTC forecast: 30-minute endpoint at 08:00 was 3564.503,
above locked anchor 3563.892, correctly bullish. Fresh native receipt
08:27:27.086 UTC. Independent M5 opening challenger 10m 0/3, 15m 1/3,
30m 2/2, with overlapping 07:00 30m excluded and incumbent MIXED.
M30 audit-only 07:30 forecast bullish but native body was neutral
(delta 0.425 vs 10% full range 0.721; actual neutral), now 1/3.
H1 07:00 actual bearish; MIXED recorded as abstention only.
No challenger has met the evidence gate.

At 08:30 UTC, seven native interval receipts were obtained with bounded retries
after temporary provider 503 responses. Strict incumbent emitted at
08:30:16.420; M1 was not confirmed, so the new paired M1 research declined
issuance. This is coverage, not a failed direction. M3 issued an independent
bearish candidate at 08:30:18.306 (incumbent MIXED). M5 opening candidate
issued at 08:30:18.367: 10m bullish, 15m bearish, 30m bearish, anchor
3566.616; incumbent MIXED for all. These were saved before expiry; no claim of
correctness yet. New endpoints: 08:40, 08:45, 09:00 UTC.
 
Updated chronological native retrospective data, not live forecasts:
M1 133/314, M2 50/132, M3 46/104, M5 97/202, M15 55/113,
M30 46/99, H1 26/54, H4 16/42, H8 5/10, H12 2/2, D1 99/199;
W1 calendar withheld. M5 10m 63/114, 15m 46/80, 30m 24/45.
M15 30m 37/61, 45m 29/44, 90m 16/24. Inputs: native distinct valid rows
M1 745, M5 377, M15 219, M30 206, H1 175, H4 181, D1 499; zero conflicting
closed rows. Neither the retro fractions nor the two M5 30m results constitute
validated probabilities or justify a model promotion.

M3 08:30 native receipt 08:33:05.671 UTC: O3566.805 H3567.992
L3565.708 C3567.698 bullish, research bearish incorrect. Independent
candidate is now 11/20 (55.0%), paired subset unchanged 6/11 vs 2/11.
At 08:33, a new bearish research M3 was recorded within issue window
(08:33:10.472); incumbent MIXED; native close expected 08:36 UTC.
M1 incumbent again withheld direction, so opening reversal remained
unissued, no paired case counted.

M3 08:33 settlement receipt 08:36:07.297: O3567.395 H3567.574
L3564.953 C3565.378 bearish, research correct, incumbent MIXED.
Final unique independent M3 count 12/21 (57.14%), 95% Wilson 36.55–75.53%,
paired subset 6/11 vs 2/11 (unchanged); average score 47.13%, Brier 0.58680.
The interim target point estimate is not robust. Another M3 candidate
bullish issued 08:36:11.543 on native opening 3565.190, incumbent MIXED,
expiry 08:39. First valid M1 opening-reversion lock at 08:36:10.119:
opening 3565.190, anchor 3565.243, both incumbent and challenger bearish,
expires 08:37; outcome pending. Both locks were saved before expiry.
 
The result counts exclude duplicates and overlapping horizons. The 08:30
M5 native body was bearish (incumbent MIXED) and remains separate from the
pending 10/15/30 minute horizons. No code in the Android executable changed.

## Frozen issue helper
```python
"""Frozen research-only M1 hypothesis: fade the first observed move from the native open.
Uses only a receipt-locked open and the exact same M1 issue-mid; never changes production.
"""
import datetime as dt,json,math,re,sys,time
from pathlib import Path
def ms(s):return int(dt.datetime.fromisoformat(s).timestamp()*1000)
def decide(o,mid):
    if not all(math.isfinite(x) and x>0 for x in (o,mid)):raise ValueError("invalid price")
    return -1 if mid-o>=.02 else 1 if o-mid>=.02 else 0
def issue(root,now):
    lines=(root/'incumbent.log').read_text().splitlines()
    fields=lines[0].split();assert fields[0]=='ISSUE' and fields[2]=='QUOTE' and fields[4]=='MID'
    ts,src,mid=ms(fields[1]),ms(fields[3]),float(fields[5])
    marker=[ms(x.split()[1]) for x in lines if x.startswith('EMITTED ')]
    assert len(marker)==1 and ts<=marker[0]<=now and now-src<=15000
    m=[re.fullmatch(r'M1 EVALUATED (bullish|bearish) anchor=([\d.]+) end=(\S+) model=(\S+)',x) for x in lines]
    m=[x for x in m if x];assert len(m)==1
    direction,anchor,end,model=m[0].groups();end=ms(end);start=end-60000
    assert start%60000==0 and start<=ts<=now<start+30000 and float(anchor)==mid
    p=root/'prospective';q=json.loads((p/'quote.json').read_text());d=json.loads((p/'1m.json').read_text())
    qr=int((p/'quote.received').read_text());r=int((p/'1m.received').read_text())
    assert q['symbol']==d['symbol']=='XAUUSD' and d['interval']=='1m' and q['marketState']=='open' and not q['stale'] and 0<=q['quoteAgeSeconds']<=15
    assert 0<q['bid']<=q['mid']<=q['ask'] and q['mid']==mid and src==min(ms(q['timestamp']),qr) and start<=r<=ts and src<=qr<=ts
    op=[float(b['open']) for b in d['bars'] if b['isOpen'] and ms(b['openTime'])==start]
    assert len(op)==1
    return dict(scope='M1_ISSUE_MID_OPEN_REVERSION_RESEARCH',origin=start,end=end,issued=now,quote_src=src,receipt=r,anchor=mid,opening_print=op[0],incumbent=1 if direction=='bullish' else -1,challenger=decide(op[0],mid),model='OPEN_REVERSION_FIXED_002_V1',incumbent_model=model)
if __name__=='__main__':print(json.dumps(issue(Path(sys.argv[1]),time.time_ns()//1000000),allow_nan=False))
```

## Frozen settlement helper
```python
"""Resolve only an already issued M1 research lock against exact native actual."""
import json,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'freshlock'))
from settle_native_scopes import settle
from issue_m1_reversion import decide
def resolve(root,actual):
    v=json.loads((root/'m1_reversion_shadow.json').read_text())
    assert v['scope']=='M1_ISSUE_MID_OPEN_REVERSION_RESEARCH' and v['model']=='OPEN_REVERSION_FIXED_002_V1' and v['origin']<=v['issued']<v['origin']+30000 and 0<=v['issued']-v['quote_src']<=15000
    d=settle(root,actual)['M1']
    assert d['start']==v['origin'] and d['end']==v['end'] and d['model']==v['incumbent_model'] and d['direction']==v['incumbent'] and v['challenger']==decide(v['opening_print'],v['anchor'])
    if 'actual' not in d:return dict(status='pending',**v)
    assert d['anchor']==v['anchor'] and d['ohlc'][0]==v['opening_print'] and d['receipt']>=v['end']
    return dict(status='settled' if v['challenger'] else 'abstained',**v,actual=d['actual'],actual_close=d['ohlc'][3],actual_receipt=d['receipt'],incumbent_correct=d['correct'],challenger_correct=v['challenger']==d['actual'] if v['challenger'] else None)
if __name__=='__main__':print(json.dumps(resolve(*map(Path,sys.argv[1:])),indent=2,allow_nan=False))
```
