# Local SQLite protection (26 Dec 2026)

## User entry point

NOTIFICATIONS → PERLINDUNGAN DATABASE SQLITE has three manual actions:

1. Periksa integritas database & cadangan — read-only SQLite quick_check on existing app-owned .db files and full verification of the native history backup.
2. Buat cadangan lokal — explicit confirmation. Privately creates a verified, versioned native closed BiQuote history backup, then attempts separate SQLite snapshots of remaining app-owned databases.
3. Pulihkan candle native yang hilang — separate explicit confirmation. Validates the entire backup before opening a healthy writable destination, then revalidates while inserting absent (timeframe, open timestamp) keys transactionally. Existing keys/receipts remain untouched. Repeating restore is idempotent.

Operations run on one background worker at a time, with no periodic scans in LIVE/voice/analysis paths. Backup/restore may briefly hold SQLite transaction locks; use during quiet periods. Integrity checks are SQLite structural checks, not proof of market data completeness or forecast accuracy.

## Safety and scope

- Native file contains only the existing native BiQuote SQLite table's valid, closed, aligned native timeframe rows. The validated original receipt timestamp is preserved. No EVTradeLabs, candidate BID, quarantine, fabricated, derived, or open candle is inserted.
- Binary format v1 uses bounded row count (500,000), bounded file bytes (40 MiB), canonical ordered keys, explicit source identity, capture time, exact numeric fields, row count and SHA-256 footer. Invalid, incomplete, future, duplicate, malformed, or oversized backups are rejected, not partially repaired. A SHA-256 checksum detects accidental alteration; it is not a digital signature or independent data-source certification.
- Stage in the same app-private no-backup directory, flush and sync file bytes, verify again, atomically rename over last good backup only after success. A failed new native backup preserves previous valid backup. Interrupted temporary stage files are removed on the next manual backup.
- Remaining app-owned .db files are independently snapshotted with SQLite VACUUM INTO only when the actual SQLite engine supports the operation (3.27+). This creates a consistent snapshot, including committed WAL content, unlike raw file copying. Each source and output is quick_check'ed; maximum 128 MiB per snapshot, 384 MiB aggregate plus the native logical backup; free-space check and at least 16 MiB margin. Unsupported engine or insufficient storage is shown as not backed up, never success. On older Android the native logical format still works. Generic snapshots are separate, for preservation only; no generic restore/replacement is exposed.
- No database files or WAL are copied directly while open, no cloud/SAF/network export, no trading or notification changes. Backup directory is in getNoBackupFilesDir, so not included in Android automatic cloud backup. It will not survive clearing application data/uninstall or device loss; install APK updates without uninstalling.
- SQLite opens use a no-op corruption callback to prevent this diagnostic tool's framework connection from deleting the damaged source. Existing app database handles are never replaced; the tool does not modify existing CandleStore's own normal database-opening behavior. Corrupt/missing destination is refused; safe maintenance/rebuild is required before restoring missing rows. Do not automatically overwrite active databases or delete any user history.
- Normal CandleStore loading and refresh rules remain. Recovered rows preserve native SQLite provenance and remain stale history until validated provider data arrives, not proof of LIVE.
- Native schema v1 verified explicitly; unknown migration or trigger refuses restore rather than trying to update unknown schema.

## Evidence

JVM: NativeHistoryBackupCodecTest 4/4 pass (ECJ Java 17, real CandleEngine, CandleTimeframe, Candle and HistoricalSourcePolicy). Tests cover exact multi-TF round trip, integrity/truncation/trailing/future-clock rejection, candidate/derived/open/invalid receipt/value rejection, duplicate/out-of-order/empty refusal.

Host SQLite WAL smoke fixture: SQLite VACUUM INTO parameter with committed WAL data produced a consistent verified snapshot; source retained post-snapshot insert, destination did not include it. This is not Android instrumentation evidence.

Android test class LocalDatabaseProtectionTest (offline): missing-only native restore, exact existing value and receipt retention, repeated idempotence, recovered STALE source, rejected tamper, corrupt source and last-good backup preserved, committed WAL snapshot when supported. Actual Android CI runtime required. Android adapter/UI compiled locally with API-shaped stubs only; physical phone storage/performance still requires validation.
