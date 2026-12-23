# Indicator Center row colors — 2026-12-23

User requested different text colors per row. Fixed high-contrast colors repeat
by category for each of all 12 timeframes: gold heading, cyan RSI/momentum/ADX,
lavender EMA, turquoise Ichimoku, peach ATR, light blue pivot, pink swing and
light neutral status. A wrapped logical row retains its color, and ATR now has
its own logical line. Live, cached, and foreground analysis updates all use the
same renderer. No indicator numbers, candle source, validity, timeframes, or
trading/notification logic changed. Unit tests check distinct palette colors
and contrast; native UI checks every actual row and all 12 timeframe sections
on the existing real Indicator Center navigation tests.
