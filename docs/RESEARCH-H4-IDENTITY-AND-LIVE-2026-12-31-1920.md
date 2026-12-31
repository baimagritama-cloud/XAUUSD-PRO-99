# Native live research and H4 frozen-artifact identity correction — 31 Dec 2026 19:20 WIB

Research host only; production and BUY/SELL unchanged; technical baseline Build #1123/Emulator #1054 remains distinct from accuracy. No model promoted.

## Higher native evidence
- M30 lock 11:30:19.606 UTC, bearish, origin opening 3556.638. Maturity 12:00 UTC native O3556.638 H3562.994 L3556.233 C3557.771. Body exceeds neutral band bullish, so candidate wrong (0/1). Exact native 6×5m aggregate and prior candle matched. Target receipt 12:00:51.251, lower 12:00:51.332. Incumbent NOT_OBSERVED; no paired inference.
- H1 independent lock 12:00:23.160 UTC, opening 3557.838; quote source12:00:20 mid3557.509; prior native [3550.775,3562.994,3550.521,3557.771] matches complete prior lower aggregate. H1 candidate bullish, score 0.5033267743 (threshold .45), expiry13:00 UTC. Native 15m/1h/4h first attempts timed out ~6s; second all HTTP200 4.2–5.0s. Source and issuance remained within the required window. H4 had complete native input but strict frozen SHA check correctly withheld it; no H4 prediction or outcome exists for this origin.

## H4 root cause and verified fix
All four host issue/settle manifests incorrectly stored an identifer missing two characters, `b9f0afc11f0d1f96d11219ece01a2d9cd53673afcb64c1141d5bed22f380d8`. Actual artifact SHA256 `b9f0afc11f0d0c1f96d11219ece01a2d9cd53673afcb64c1141d5bed22f380d8`.
Independently reproduced original H4 training on the identical local private archive SHA decfa55320a6afed2397abe2c4bc3ab3f7a6316d10a7376397720c8de733f1a9, with unchanged chronological split and model selection: 491 training, validation42/105, untouched EV holdout43/104, logistic ridge threshold .40. Reproduced joblib was byte-for-byte identical to existing frozen model (4103 bytes). No data, weights, training rules, threshold, timestamps, or previous lock changed. Only correct the pinned manifest identifier. Future H4 origin16:00 UTC; never backdate 12:00.
Corrected four files:
- higheropen1231/issue_higher_open_shadow.py SHA3b10023f6ee76749da1444d5a342173271bad4e773be40996eb3ed72975f183e
- higheropen1231/settle_higher_open_shadow.py SHA319942efb913bbb8305b82821d8c541671728749c34cdd9eb6c7fff2cb08ec78
- higherstandalone1800/issue_higher_only.py SHA1c2b9508f6c76282d098ccd6c320c3351e77935604b0346d505b3417ef4d7373
- higherstandalone1800/settle_higher_only.py SHA692700c54da313346e01f2924c7a711945cdbe02d124fcf32609dec0842516c2

New preflight `python -m unittest discover -s higherstandalone1800 -p 'test_*.py' -v`: 3 tests pass (12 manifest digest assertions across 4 scripts, exact native matching and mismatch withholding). Preflight code SHA b7cbafa0e0ac7adcc6a6cff91e99e52175745074b2f865b7dcebc4858fe5d6fd:
```python
import unittest,ast,hashlib
from pathlib import Path
BASE=Path(__file__).resolve().parent.parent
class FrozenIdentityTest(unittest.TestCase):
 def test_manifest_ids(self):
  for path in ('higheropen1231/issue_higher_open_shadow.py','higheropen1231/settle_higher_open_shadow.py','higherstandalone1800/issue_higher_only.py','higherstandalone1800/settle_higher_only.py'):
   node=next(x for x in ast.parse((BASE/path).read_text()).body if isinstance(x,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='S' for t in x.targets))
   manifest=ast.literal_eval(node.value)
   for tf,spec in manifest.items():
    with self.subTest(script=path,tf=tf):
     self.assertEqual(hashlib.sha256((BASE/'higheropen1231'/f'shadow_{tf}_open.joblib').read_bytes()).hexdigest(),spec[-1])
if __name__=='__main__':unittest.main()
```
Run preflight before higher capture. Do not auto-accept differing identities or weaken assertions.

## New actual settled windows
- M5 11:45 10m bullish wrong actual C3558.261 vs prior anchor3559.929. 11:40 30m both bullish wrong C3553.417 vs3560.587 (independent). 12:05 opening model 10m bearish correct C3553.021 vs3556.315;15m bullish wrong C3555.467. Old MIXED both. 12:10 required native context failed HTTP503, no lock. 12:15 new 10/15 bullish,30 bearish; incumbent MIXED, independent 10/30 ends12:25/45,15 overlap ends12:30.
- M15 11:45 bearish correct (native O3560.165 H3562.950 L3556.233 C3557.771), incumbent MIXED; not a paired improvement. 12:15 bearish vs MIXED pending12:30. No duration lock.
- M3 12:03 opener bullish correct, follow bearish wrong O3555.015 C3556.064; 12:06 opener bearish correct, follow bullish wrong O3556.110 C3555.247. Old MIXED. 12:15 opener/follow bullish and old bearish wrong, actual neutral (body .192 <= .3329 range threshold). M2 12:06 bearish original and fade wrong, actual neutral (body -.049 vs .1277 neutral threshold). M1 no new directionally confirmed lock.
- 12:20 native1m HTTP503, fresh retry 12:20:19.139 succeeded, exact expired records accepted only at available native receipts. No backdated forecasts or synthetic market.

## Cumulative prospective research, independent windows
M1 fade 7/12 vs old4/12 paired; M2 opening4/17, paired2/6 vs3/6; M2 fade3/13 vs base4/13, paired0/4 vs2/4. M3 opening20/47, paired9/20 vs4/20; follow3/16 vs base5/16, paired2/9 vs2/9. M5 10m5/13,15m6/12,30m6/9 (66.7%), paired respectively1/2 vs0/2,1/2 vs1/2,1/3 vs0/3. M5 quote fade4/9 vs base5/9. M15 1/2, one paired 0/1 vs1/1. M30 0/1 standalone, H1 pending, H4 withheld. No candidate passed stable criteria. Keep data source, timeframe, horizon and actual direction separate; sample hit rate is not individual probability.
