# Yellow metallic sideways quote — 2026-12-23

User clarified the large robotic numeric live price also needs metallic yellow
when sideways. For the displayed numeric tick, sideways means a new validated
observation whose two-decimal mid price is unchanged. Duplicate render calls
do not count as new ticks; they keep the prior color. Up/down are green/red;
first/unavailable remains neutral gold. The existing chart line and chart
badge directions remain unchanged. Same validated quote, no new market trend
logic, signal change or prediction. Native bitmap test verifies actual yellow
glyph shades, duplicate render, rise following flat and neutral reset.
