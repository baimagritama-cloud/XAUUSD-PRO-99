# Audit binary M5 yang terkunci sebelum hasil — 1 Januari 2027, 01:30 WIB

Research only, independently of production-like M5 body/10/15/30 and the standalone opening model. Earlier frozen binary 10/15-minute model logs had not all been settled into individual immutable outcomes. A separate audit helper now verifies the exact original quote (symbol, OPEN, no stale, source+receipt before issue, age <=15s), native 5m receipt before issue, issue <30s after aligned origin, exact model digest, prior native OHLC/anchor, and finite binary scores. Settlement requires actual later native 5m receipt after expiry, identical anchor OHLC, all contiguous closed bars through endpoint, and no conflicting rows. No directional output inferred from MIXED or abstain. Earliest valid actual receipt retained per origin/horizon; each horizon separately excludes overlapping opportunities (including abstained opportunities). No rerun of existing locked predictions; no model selection using these outcomes.

| Horizon | Valid locks | Non-overlap directional | Correct | Abstained | Overlap excluded | Coverage |
|---|---:|---:|---:|---:|---:|---:|
|10m|36|3|3|28|5|3/31=9.7%|
|15m|36|2|0|23|11|2/25=8.0%|

Last actual 18:15 UTC origin: 10m abstained, 15m bearish, prior close 3581.741, actual 15m close 3583.077 (wrong), native actual receipt 18:30:25.030 UTC. 10m actual endpoint 3582.148 is recorded only for abstention, not a correct prediction. Independent comparator not present. Three correct of three is a tiny sample, and 9.7% coverage fails the frozen 35% floor; 15m fails entirely. No promotion or gate change. Local helper tests rejected late issue and altered anchor, and before-expiry actual receipts remained pending. Exact helper SHA256 e3e56c316f7cf2aa94b684443e67e57f82a8c745a7eb87b5efb985feb4019516; summary SHA of code 5ade440376afce5008bb9c7686306d88135da0fdd7fe5eebee5a80abee3c62a9.

M30 18:30 native source transport failed both attempts, no issue or score. Independent audit of other valid scopes continues.