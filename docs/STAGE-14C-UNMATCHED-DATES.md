# Target 1.11 — unmatched dates
Actual local Python execution on original EVTradeLabs M1/D1 gzip and downloaded BiQuote artifact 15603107168 (run 46883298244).
Verified computed SHA256: ZIP 38d0af7b1a02539047204a01027672e63f3d35aa5f889aa138c65a6d4eab5078; reference JSON f962178b431191d2c6936967a770ff317be4702677a3d73781a1fb07894e910c; D1 gzip b9565407fec5af9f8f4b15a0bfac2db2159efec6d57a20c381eb59877399df11; M1 gzip f83f4589a6571521c0616bf3ae911fdcee92318cf4f3fedbd449ef4b80230078.
Date sets: candidate 278, reference 277, intersection 276.
2026-07-31 Friday and 2026-08-21 Friday: candidate-only, each 1260 M1 rows and 1260 unique timestamps, first 00:00 UTC last 20:59 UTC. Aggregation of first open, max high, min low, last close exactly matches original D1 for both bid and ask on each date. Preceding Thursday present in both sources, following Saturday absent in both.
2026-11-23 Monday: reference-only, zero candidate M1 rows, outside candidate coverage ending Nov 22. Nov 22 present in both, Nov 24 absent in both fixed inputs.
Internal consistency is established, not independent market truth or cause of reference omissions. Retain unmatched candidate dates pending calendar and acceptance review. No synthetic candles, no production import. Target 1.11 diagnostic scope complete; next 1.12. No emulator rerun.
