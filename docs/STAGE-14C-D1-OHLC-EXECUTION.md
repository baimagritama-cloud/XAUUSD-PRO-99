# Stage 14C D1 OHLC execution evidence
2026-12-02. Actual local Python execution read GitHub artifact 15603107168 (run 46883298244) and original EVTradeLabs 2026 D1 gzip. ZIP SHA256 38d0af7b1a02539047204a01027672e63f3d35aa5f889aa138c65a6d4eab5078; reference.json SHA256 f962178b431191d2c6936967a770ff317be4702677a3d73781a1fb07894e910c. Both match previously recorded digests. Actual date intersection: candidate 278, reference 277, matched 276; candidate-only 2026-07-31 and 2026-08-21; reference-only 2026-11-23. This directly confirms earlier date intersection claims.
For each matched UTC date Python computed abs(candidate field - reference field), separately for bid and ask. Actual output rounded to four decimals:
| Side | Field | Median USD | Max USD |
|---|---|---:|---:|
| Bid | Open | .3735 | 187.914 |
| Bid | High | .3670 | 101.503 |
| Bid | Low | .3020 | 187.445 |
| Bid | Close | .3390 | 12.510 |
| Ask | Open | .5145 | 187.144 |
| Ask | High | .4275 | 102.253 |
| Ask | Low | .4965 | 186.515 |
| Ask | Close | .4710 | 13.260 |
1104 comparisons per side, 2208 total. Targets 1.6 and 1.7 actual comparison completed. This was an inline Python execution, not a standalone execution of scripts/stage14c_compare_d1_ohlc.py. Reference quote side remains unknown; lower bid median is not proof of quote semantics. No production acceptance, raw data committed, or new emulator test requested. Next target 1.8.
