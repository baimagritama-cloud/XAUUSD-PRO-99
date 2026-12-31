"""Copy exact checked-out production pure-Java sources to isolated audit workspace.
Strip only unrelated Android I/O adapters, keeping the referenced method bodies verbatim.
No persistent storage, notifications or production source changes."""
from pathlib import Path
import shutil,sys
if len(sys.argv)!=3:
    raise SystemExit("usage: prepare.py REPO_ROOT AUDIT_WORK")
root=Path(sys.argv[1]).resolve()
base=root/'app/src/main/java/com/xauusdpro99/data'
work=Path(sys.argv[2]).resolve()
here=Path(__file__).resolve().parent
src=work/'src/com/xauusdpro99/data'
names="""candle/Candle candle/CandleEngine candle/CandleTimeframe candle/MultiTimeframeEngine candle/M1MinuteForecast history/HistoricalSourcePolicy indicator/IndicatorEngine pattern/CandlePatternEngine structure/MarketStructureEngine structure/SupplyDemandEngine signal/SignalScoringEngine alert/MarketAlertEngine alert/HigherTimeframeContext alert/MonitoringTrendContext alert/ClosedCandleReference alert/DirectionContext alert/LevelReaction alert/LiveZoneVisitLedger alert/ScalpCandleContext alert/TrendContinuationEngine prediction/CandleForecastEngine prediction/CausalForecastCalibration prediction/ChartTimeframeForecast prediction/AdaptiveDirectionPair prediction/ForecastHorizonLevel prediction/ForecastTargetTouch prediction/M5HorizonForecast prediction/EarlyBreakoutSetup prediction/MarketRegimeEngine prediction/NewsConfidenceContext candle/ClosedCandleCacheKey candle/FastTimeframeTrend candle/M1ForecastFeed prediction/AdaptiveDirectionAudit prediction/CandlePathEngine""".split()
for n in names:
    p=src/(n+'.java')
    p.parent.mkdir(parents=True,exist_ok=True)
    text=(base/(n+'.java')).read_text()
    # exact Android-independent method bodies, with public visibility only for host entry.
    if n=='candle/MultiTimeframeEngine':
        a=text.index('    static List<Candle> aggregateClosedM1')
        b=text.index('    static List<Candle> aggregateClosedD1')
        text='package com.xauusdpro99.data.candle;\nimport java.util.*;\npublic final class MultiTimeframeEngine {\n'+text[a:b].replace('    static List<Candle> aggregateClosed','    public static List<Candle> aggregateClosed')+'}\n'
    elif n=='candle/M1ForecastFeed':
        a=text.index('    static boolean ready(')
        b=text.index('    static boolean usable(')
        text='package com.xauusdpro99.data.candle;\npublic final class M1ForecastFeed {\n'+text[a:b]+'}\n'
    elif n=='prediction/AdaptiveDirectionAudit':
        a=text.index('    static int[] predictions(')
        b=text.index('    static void next(')
        text='package com.xauusdpro99.data.prediction;\nimport com.xauusdpro99.data.candle.*;\npublic final class AdaptiveDirectionAudit {\n'+text[a:b]+'}\n'
    p.write_text(text)
for n in ('LiveLock.java','FreshReplay.java','PathLiveStart.java'):
    shutil.copyfile(here/n,src/'prediction'/n)
shutil.copyfile(here/'capture.sh',work/'capture.sh')
(work/'classes').mkdir(exist_ok=True)
