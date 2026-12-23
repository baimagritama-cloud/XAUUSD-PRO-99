# Candlestick zoom to individual bars

User reported that pinching did not actually widen or enlarge candle bodies. The existing horizontal viewport stopped at 10 bars and capped body width at 8 physical pixels; every zoom also used the global supply/demand range, compressing the visible OHLC vertically.

Keep the full 300 closed candle overview and double-tap reset. Pinch now permits 1–300 bars; spacing-based body width grows up to 96dp. The zoomed price axis fits visible OHLC plus current validated LIVE quote when at newest bars, with padding. All zones and S/R remain in the price list; only genuine visible segments/boundaries are plotted and touchable. Out-of-range zone callout connectors are clipped. No candle, indicator, prediction, feed or trading-gate data is modified. Horizontal drag remains usable at one-bar zoom.

Native fixture dispatches two-finger gestures in portrait and landscape dimensions for all twelve timeframes and checks one candle, full stored history, enlarged body width/height, real green bitmap pixels, visible LIVE line, all price levels and single-bar pan/zoom-out. Existing full 300-candle overview, glow and gesture assertions remain; minimum changes from 10 to 1 in assertions and unit tests.
