# Actual local input integrity and provisional date audit

2026-12-02. Python read original candidate D1 2026 gzip: 278 rows, 278 unique UTC dates, all timestamps aligned to UTC midnight. Reference date set reconstructed from chat as Jan 1–Nov 23 excluding Saturdays and Apr 3, Jul 31, Aug 21; not a direct parse of the original JSON. Computed 277 reference dates, 276 intersection, candidate-only Jul 31 and Aug 21, reference-only Nov 23 (outside candidate range). This is provisional; target 1.5 remains open until full JSON parsing. No production changes.

SHA-256 of original local compressed bytes (not provider-authenticated):
```
65041dfcf1256a63e9eac9881c0aeff091134f6b6f954b24ead925ecdf44c07d  2020.json.gz
bedff3db15818f4aa0aa926f56ef6349ddefeb77422a1d8beff1ea826d0fc511  2021.json.gz
4d50714a28d35029fe4c05c9fb2b3b0dc582c472b9ab6e5f2ca97069565de778  2022.json (1).gz
d0121bfb60cedcc400eaeaf3f3424f59e539e6b5d8c01b81d7bfe0a6ab4d6eed  2023.json.gz
1de91775365c1a6594a2aef4f1f9bb9930e4a5d6fbbe6fb7270aded54e46222d  2024.json.gz
01b99be04bd28f3294f784966b7c843a9fbcde7cd8e1195d83b58e2ac79128f4  2025.json.gz
b9565407fec5af9f8f4b15a0bfac2db2159efec6d57a20c381eb59877399df11  2026.json(1).gz
f83f4589a6571521c0616bf3ae911fdcee92318cf4f3fedbd449ef4b80230078  2026.json.gz
```

## Independent checksum verification — 2026-12-02
Executed `sha256sum /mnt/data/evtrade/*.gz` on the eight original local files. All eight digests matched the table above exactly. This verifies local byte integrity, not provider authenticity. The complete BiQuote JSON was not recoverable from prior chat retrieval; the date intersection remains provisional. Target 1.5 remains open. No new emulator tests or production changes.

## Actual timestamp transcription audit — 2026-12-02
User resupplied full BiQuote JSON in chat. Explicitly transcribed every displayed date (not generated from a calendar) into Python; compared against original EVTradeLabs gzip timestamps. Reference monthly counts Jan–Nov: 26,24,27,25,26,26,26,25,26,26,20. Python output: reference 277 unique of 277; candidate 278 unique of 278; intersection 276; candidate-only 2026-07-31 and 2026-08-21; reference-only 2026-11-23 outside coverage. All candidate timestamps UTC midnight. Actual sha256sum execution on eight local files matches all documented hashes. Date-set comparison passed; full original JSON machine parsing, reference hash and closed-bar validation still outstanding under the existing target 1.5 gate. No raw data uploaded or production changes.
