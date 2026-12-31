"""Two-stage M3 direction research: neutral-vs-directional first, then sign.
Strict chronology, separate EV BID development / BQ MID revalidation,
no changes to production, no neutral relabeling or raw source redistribution."""
import sys,json
from pathlib import Path
src=Path(__file__).with_name('m3_opening.py')
if not src.exists():src=Path('../m3open1231/m3_opening.py')
exec(src.read_text().split('ev=archive()[60]')[0])
archive_m1=archive()[60]
x,y,t=m3_features(archive_m1)
cut1=int(.70*len(y));cut2=int(.85*len(y))
train=np.flatnonzero((np.arange(len(y))<cut1)&(t+180<=t[cut1]))
valid=np.flatnonzero((np.arange(len(y))>=cut1)&(np.arange(len(y))<cut2)&(t+180<=t[cut2]))
test=np.arange(cut2,len(y))
def estimator():
 return HistGradientBoostingClassifier(max_iter=70,learning_rate=.045,max_leaf_nodes=8,min_samples_leaf=100,l2_regularization=20,early_stopping=False,random_state=31)
# Neutral is actual |body| <= 10% range, not an error discarded from accuracy.
neutral=estimator();side=estimator()
neutral.fit(x[train],(y[train]==0).astype(int))
directional=train[y[train]!=0]
side.fit(x[directional],y[directional])
def probabilities(z):
 pn=neutral.predict_proba(z)[:,1]
 ps=side.predict_proba(z)
 return np.column_stack(((1-pn)*ps[:,0],pn,(1-pn)*ps[:,1]))
def forecast(z,threshold,neutral_max):
 if len(z)==0:return np.empty(0,dtype=int)
 p=probabilities(z);k=np.argmax(p,axis=1);d=np.array([-1,0,1])[k]
 return np.where((p[:,1]<=neutral_max)&(np.max(p,axis=1)>=threshold),d,0)
options=[]
for threshold in [.40,.45,.50,.55,.60]:
 for neutral_max in [.12,.18,.25]:
  z=score(forecast(x[valid],threshold,neutral_max),y[valid]);adequate=z[1]>=30 and z[1]>=.35*z[2]
  options.append((adequate,wilson(z[0],z[1]),threshold,neutral_max,z))
adequate,_,th,nmax,v=max(options,key=lambda a:(a[0],a[1],a[2],-a[3]))
te=score(forecast(x[test],th,nmax),y[test])
res=dict(train=len(train),ev_validation=v,ev_holdout=te,threshold=th,neutral_max=nmax,biquote=[])
# Use actual BQ union (same source, receipt-safe); time slices are independent by origin.
bx,by,bt=m3_features(readnative('raw/1m.json'));oldmap=incumbents('all_replay.log');old=np.array([oldmap.get(int(a),0) for a in bt])
p=forecast(bx,th,nmax);prob=probabilities(bx)
dates=['2026-12-31T00:40:00Z','2026-12-31T02:36:00Z','2026-12-31T03:36:00Z','2026-12-31T04:36:00Z']
cuts=[int(pd.Timestamp(k).timestamp()) for k in dates]
for j,cut in enumerate(cuts):
 mask=(bt>=cut)&((bt<cuts[j+1]) if j+1<len(cuts) else True)
 paired=mask&(p!=0)&(old!=0);n=int(paired.sum());a=score(p[mask],by[mask]);ch=int(((p==by)&paired).sum());base=int(((old==by)&paired).sum())
 neutral_actual=mask&(by==0); neutral_pred=mask&(prob[:,1]>nmax)
 brier=float(np.mean((prob[mask,1]-(by[mask]==0))**2)) if mask.any() else None
 gate=adequate and v[1]>=30 and v[0]>=.57*v[1] and te[1]>=30 and te[0]>=.57*te[1] and te[1]>=.35*te[2] and n>=30 and ch>=.57*n and ch>base and wilson(ch,n)>.5 and a[1]>=.35*a[2]
 res['biquote'].append(dict(start=dates[j],all=a,baseline=score(old[mask],by[mask]),paired=[ch,base,n],neutral_actual=int(neutral_actual.sum()),neutral_excluded=int((neutral_actual&neutral_pred).sum()),neutral_brier=brier,pass57=bool(gate)))
print(json.dumps(res,indent=2));json.dump(res,open('m3_neutral_results.json','w'),indent=2)
