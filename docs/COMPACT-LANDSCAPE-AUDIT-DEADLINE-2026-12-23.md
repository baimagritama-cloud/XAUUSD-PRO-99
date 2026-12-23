# Compact landscape audit timeout (23 Dec 2026)

Emulator #974 and #975 main jobs ended at the 600-second instrumentation deadline (exit 124), not on a failing assertion. #974 emitted instrumentation status 0 after all six captures and four real settings controls were verified, but Orchestrator had not exited. #975 completed all 12 selectors, EMA, OHLC and level details, and indicator colors before the limit. Evidence ZIP checksums and CRC verified: #974 artifact 17628176348 / ed1080cd33b9d14f20db40330c102334458a4fa2404e720b200b219618146a9c; #975 artifact 17628773588 / 3b6774cab1cac42cdf4e9cfb997b4f0511ae467d2b2804c1e50877d10f195d83.

Align the expanded compact interaction audit with the existing 900-second Full HD budget. Native actions, assertions, required screenshots and bounded waits remain unchanged. No production behavior changes. Timeout or assertion failure still fails CI; a passing successor is required.
