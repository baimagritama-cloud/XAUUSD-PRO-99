# Market regime / news context — 26 Dec 2026

The Signal Center forecast audit can display a separate descriptive context for all 12 timeframes and relevant USD economic calendar release windows. No probability or direction is invented or overwritten. No trade entry, hard gate, voice behavior or SignalR monitoring is changed.

- Regime: 36 validated closed bars; prior 24 median candle range compared with recent 5 mean range (extreme >=2.5x). Twelve observed closes provide signed displacement and net/path efficiency. Trend requires efficiency >=0.60 and displacement >=2 median ranges; sideways <=0.35 and <=2 ranges; remaining cases transitional. Fresh snapshot and valid receipt are required. Strict adjacency outside D1; D1 permits up to four observed daily intervals but cannot certify exchange-calendar coverage. W1 is not manufactured. Gap/insufficient/stale => unavailable.
- Regime hypothesis: trend continuation, sideways reversion toward prior closed-price mean, extreme/transition abstain. Retrospective paired next-candle directional audit for the current regime, against same-case last-candle persistence, using chronological prefix excluding each following target. Report n, hits and coverage rather than guaranteed confidence. Historical data observed now may not have been available at those retrospective origins: not live-forward testing or model promotion.
- News context: atomic calendar snapshot, LIVE status and age <=30 min. Known noncancelled event schedules only, HIGH window 30 min before/after; MEDIUM or UNKNOWN 15 min; LOW omitted. A post-scheduled timestamp does not prove actual release; report actual only when provider supplies it. Unknown/expired calendar not treated as clear. No numerical confidence reduction or uplift without a held-out, same-source, same-horizon cohort demonstrating it. This contextual warning is not a change to empirical probability.
- Scope: no private history mingling. Real-market calibration and physical-device UI remain separate validation tasks.

## MainActivity integration
Add a dedicated audit button immediately after existing `signalPage.addView(forecastAudit,matchWrap());` (before path audit or later signal controls), or append this report to the existing forecast audit. Recommended append avoids introducing new navigation geometry:

Replace only the existing forecast audit listener, preserving the button and reenable semantics:

```java
forecastAudit.setOnClickListener(v->{
    forecastAudit.setEnabled(false);
    final long contextAt=System.currentTimeMillis();
    final boolean contextLive=voiceMarketFresh();
    final Map<CandleTimeframe,CandleEngine.Snapshot> contextSnapshots=
            (backgroundMonitoring||MarketMonitoringService.isActive())
                ?MarketMonitoringService.currentCandleSnapshots():latestSnapshots;
    CandleForecastAudit.readSummary(report->{
        String context=com.xauusdpro99.data.prediction.MarketRegimeNewsReport.render(
                contextSnapshots,economicNewsEngine,contextAt,contextLive);
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            forecastAudit.setEnabled(true);
            new AlertDialog.Builder(this).setTitle("Audit prediksi candle")
                    .setMessage(report+"\n\n"+context).setPositiveButton("OK",null).show();
        });
    });
});
```

The captured timestamp is before audit computation. Calendar snapshots fetched after it are refused (no look-ahead); forecast source map is captured from owner at click; UI may update before dialog renders, but the report remains a snapshot-at-click audit, not continuously LIVE.
