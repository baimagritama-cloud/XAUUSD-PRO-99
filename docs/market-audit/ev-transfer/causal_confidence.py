"""Research-only confidence tagging (not a direction model or BUY/SELL filter).
For exact production-core direction replay, estimate online correctness of each
issued prediction from earlier fully settled cases. No current candle outcomes,
no cross-source prices, no retrospective alteration of direction or coverage.
"""
import json,sys
from pathlib import Path
# Reuse the exact native validation, complete-candle features and outcome definitions
# of the earlier independent retrospective error audit.
p=Path(__file__).with_name('exact_core_error_shadow.py')
if not p.exists():p=Path('../coreerror1231/exact_core_error_shadow.py')
sys.argv.insert(1,'unused')
exec(p.read_text().split('# Exact-incumbent error correction trained')[0])
inc={}
for line in open('all_replay.log'):
    if line.startswith('CASE '):
        a=line.split()
        inc[a[1],int(pd.Timestamp(a[2]).timestamp())]=int(a[4])
data=native()
cuts=[int(pd.Timestamp(t).timestamp()) for t in ('2026-12-31T00:40:00Z','2026-12-31T02:36:00Z','2026-12-31T03:36:00Z')]
results=[]
for tf in SPECS:
    for h in ([1,2,3,6] if tf=='M5' else [1]):
        x,y,t,end,measurement=features(data[tf],tf,h)
        old=np.array([inc.get((tf,int(i)),0) for i in t]); mask=old!=0
        x,y,t,end,old=x[mask],y[mask],t[mask],end[mask],old[mask]
        keep=nonoverlap(t,end);x,y,t,end,old=x[keep],y[keep],t[keep],end[keep],old[keep]
        # Last closed candle and preceding shortest-window price movement;
        # relative range based only on previously closed candles.
        group=list(zip(old.tolist(),(x[:,6]*old>0).tolist(),(x[:,2]>1.25).tolist()))
        ok=old==y; estimate=np.full(len(y),np.nan); baseline=estimate.copy();support=np.zeros(len(y),int)
        for i in range(len(y)):
            history=np.flatnonzero((end<=t[i])&(np.arange(len(y))<i))[-180:]
            if len(history)<30:continue
            # Beta(2,2) prior; group shrinks to side estimate, side to global.
            pg=(int(ok[history].sum())+2)/(len(history)+4);baseline[i]=pg
            side=history[old[history]==old[i]];ps=(int(ok[side].sum())+12*pg)/(len(side)+12)
            local=np.array([j for j in side if group[j]==group[i]],dtype=int);support[i]=len(local)
            estimate[i]=(int(ok[local].sum())+12*ps)/(len(local)+12)
        def metric(scope):
            eligible=scope&np.isfinite(estimate)
            selected=eligible&(estimate>=.57)&(support>=8)
            n=int(eligible.sum());s=int(selected.sum());hit=int((selected&ok).sum())
            return dict(all_issued=int(scope.sum()),eligible=n,base_hits=int((eligible&ok).sum()),
                        tagged=s,tagged_hits=hit,coverage=round(s/max(1,int(scope.sum())),4),
                        wilson=round(wilson(hit,s),4),
                        brier_context=round(float(np.mean((estimate[eligible]-ok[eligible])**2)),6) if n else None,
                        brier_global=round(float(np.mean((baseline[eligible]-ok[eligible])**2)),6) if n else None)
        result=dict(tf=tf,h=h,measurement=measurement,earlier=metric((t>=cuts[0])&(t<cuts[1])),
                    second=metric((t>=cuts[1])&(t<cuts[2])),latest=metric(t>=cuts[2]))
        results.append(result);print(json.dumps(result))
json.dump(results,open('confidence_results.json','w'),indent=2)
