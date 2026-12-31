"""Frozen historical-selected reversal exceptions on new BiQuote-only retrospective cohort.
No retraining or threshold choice on this cohort. Not a prospectively issued phone signal."""
import json,sys
from pathlib import Path
source=Path(sys.argv[1]) if len(sys.argv)>1 else Path('../reversal1231/reversal_exception.py')
selection=Path(sys.argv[2]) if len(sys.argv)>2 else Path('../reversal1231/reversal_exception_results.json')
sys.argv.insert(1,'unused-private-archive')
src=source.read_text()
exec(src[:src.index('ev=archive();')])
# prior model and event definitions fixed before scoring close outcomes.
selected=json.load(open(selection))
inc={}
for l in open('fresh_replay.log'):
 if l.startswith('CASE '):
  x=l.split();inc[x[1],int(pd.Timestamp(x[2]).timestamp())]=int(x[4])
bq=native()
fresh=int(pd.Timestamp('2026-12-31T00:40:00Z').timestamp())
res=[]
for row in selected:
 tf,h,rule=row['tf'],row['h'],row['rule']
 if tf not in bq:continue
 p,y,t,end,names=cases(bq[tf],tf,h)
 mask=t>=fresh;p,y,t=p[mask],y[mask],t[mask]
 i=names.index(rule);old=np.array([inc.get((tf,int(tt)),0) for tt in t])
 changed=(p[:,i]!=0)&(old==-p[:,i]);new=np.where(changed,p[:,i],old)
 n=int(changed.sum());ch=int(((new==y)&changed).sum());bh=int(((old==y)&changed).sum())
 total=score(new,y);base=score(old,y)
 a=dict(tf=tf,h=h,rule=rule,eligible=len(y),changed=[ch,bh,n],patched=total,incumbent=base)
 res.append(a);print(json.dumps(a))
json.dump(res,open('newholdout_reversal_results.json','w'),indent=2)
