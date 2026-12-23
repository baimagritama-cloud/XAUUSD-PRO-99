# Metallic live quote digits — 2026-12-23

User requested green metallic on a rising big LIVE price and red metallic on
a falling one, using robotic text. Retain Orbitron Bold and native price
layout, exact displayed mid value, gold neutral for first/unavailable, and
static gold panel borders. The big price reuses the chart's existing validated
two-decimal direction; unchanged display price retains its last color, freshness
loss resets to neutral. No second direction algorithm, altered signal gates,
candle data, live line color, price source or quote timing. The vertical gradient
uses five shades; the UI test checks actual bitmap green/red glyph pixels,
same-price behavior and neutral reset, plus actual header font and synchronized
direction. CI verification pending.
