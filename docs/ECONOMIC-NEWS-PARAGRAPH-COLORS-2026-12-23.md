# Economic News paragraph colors — 2026-12-23

The user requested different text colors for each paragraph in the News panel.
Dashboard text is gold and each complete event paragraph (including separator,
release details, actual/forecast, reaction and spread) has one distinct readable
neon/pastel color. Sixteen event colors remain distinct in the displayed 15-event
example; if more than 16 events appear, the palette cycles with no adjacent
repetition. The color is presentation only, not impact or market direction.
Existing text content, calendar source, status, refresh and notifications are
unchanged; the unavailable and loading text remains truthful. Unit tests cover
distinct colors, contrast and exact paragraph boundaries; native UI checks
every paragraph present in real News screen.
