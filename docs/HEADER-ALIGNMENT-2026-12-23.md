# Header alignment — 23 Dec 2026

User requested two REFRESH cards symmetrical and aligned with regular timeframe cards in landscape, plus Bid/Ask/Spread and LIVE/STALE Background Monitoring text moved to center.

Center 40dp refresh controls vertically in the existing 54dp timeframe strip; preserve width, touch handler, scroll, expanded forecast card height, row height, chart viewport and all animations. Center the bid/ask/spread and status text in each quote panel, both orientations. Keep timestamp ticker movement and raw quote tap details unchanged.

Add actual view top/height equality assertions (regular M1 versus each refresh card, within one pixel for rounding) and text horizontal gravity checks to existing header UI audit, preserving all old tests. Marker QUOTE_TEXT_CENTERED_REFRESH_TIMEFRAME_AXIS_VERIFIED. No changes to quote, prediction, voice, thresholds or service behavior. CI pending.
