# Independent M5 transport fallback and native outcomes — 31 Dec 2026 21:20 WIB

User requested manual APK audit while automatic research continues. Personal #1119 link delivered, standard verified #1123 GitHub artifact also provided for another device (not bundled EV seed, no same-signer update verified). No candidate promoted; no bypass of BUY/SELL gates. Technical Build #1123/Emulator#1054 remain distinct from statistical qualification.

## Native source failure and bounded M5 fallback
Full-context captures at14:03,14:05,14:06 and14:15 UTC failed required native context due HTTP503/timeouts. No backdated issue, no absence counted as prediction failure. Existing M5 opening models only require prior completed lower features and observed open; full incumbent context is necessary for paired comparison, not for an explicitly standalone model.
Created separate research-only M5 transport with 1m limit64/native5m limit8, fresh quote bounded retry, exact same float32 prior lower feature vector checked against full native prefix, prior target candle must match exact 5×M1 aggregate, observed target opening equality; original prior-close endpoint, .02 boundary, same frozen model per 10/15/30. Exact issue30s/quote age15s stay unchanged. Incumbent null NOT_OBSERVED never inferred; standalone scores not pooled with full-context research, nonoverlap within each horizon. 2 fixture tests PASS exact actual chain and reject gap, Bash syntax PASS.

Files/hash:
- m5standalone1410/issue.py f0bfc9f26e8c2d99f6b9de28e5fad64a966f83bab9bd94b5e8121e83e7ff2a5e
- settle.py e6731245aa68798fd507f723b29f29dcece77fcf9d994c1af722c85634e91b30
- capture.sh 90e25eaca1ec87ad3e984b16c2c465f3aa53385bf1b864afde100e3b555331a4
- summarize.py f5343edc1fa041d934a48e1d762910f765273d8ca9d1d883b2a5fdbaca929d1e
- test_settle.py 8aec30b8ce2e7a62719e38830351b7999ef4749f9551bc1ba8fcfa16e02779ce
First actual lock 14:10:21.354 UTC, all three bullish, anchor native3583.351, opening3583.145, prior [3572.365,3586.627,3572.093,3583.351] exact lower aggregation, quote source14:10:18 mid3584.082. Initial native timeouts, both retry HTTP200 (1m3.251s/5m2.742s), quote first HTTP200. 14:20 first endpoint C3589.581 versus3583.351 correct, actual receipt14:20:23.222 after bounded fresh retry from HTTP503. 10m1/1, 15m expiry14:25, 30m expiry14:40. No comparator or pooled claim.

## Other native results
- H1 second lock13:00 bearish wrong; actual14:00 O3553.153 H3572.945 L3550.602 C3568.549, native 4×15m matched, receipt14:00:17.565. H1 standalone0/2. Third lock14:00:20.965 bullish score.52016507 opening3568.475, exact prior above, quote14:00:19 mid3568.330, expiry15:00. Initial timeouts, bounded retry succeeded3.524/3.308s, first quote200. M30 remains0/1, next14:30.
- M3 15m second 13:51 bearish wrong, actual14:06 C3575.071 vs3568.125 exact complete 15×1m. 0/2. Third lock14:09:19.785 bearish score.5343175, anchor3575.367, opening3575.624, prior [3575.116,3577.325,3573.286,3575.367], quote14:09:17 mid3578.779; expiry14:24. Bounded1m retry2.007s, quote first200. Still frozen model; no old inferred.
- M15 13:45 candidate bearish wrong, old bullish correct native O3565.196 H3572.945 L3562.888 C3568.549. First duration90m bearish wrong actual14:15 close3582.785 versus3553.283. Second 30m bullish right same actual versus3564.966; 30m1/2,45m0/1 pending second14:30,90m0/1 (second overlap expires15:15, excluded).
- M5 original context 13:45 10 bearish wrong at13:55, 1335 30 bearish wrong actual14:05 C3572.645 vs3556.666; 13:45 30 abstained. All fresh complete prior endpoints only. No new paired direction lock after13:45 due incomplete source context.
Cumulative full-context independent original: M1 fade8/16 vs7/16 paired; M2 opener5/20 vs old4/7 on paired cohort (candidate2/7); M3 opener24/54, paired9/21 vs4/21, follow7/23; M5 10m7/19,15m6/15,30m6/12 (50%, separate from standalone); M15 next-body2/6 paired0/3 vs2/3. Stable accuracy qualification: none. User informed21:00 rank,21:01 manual APK,21:20 first standalone M5 10m correct and M3 15m0/2.
