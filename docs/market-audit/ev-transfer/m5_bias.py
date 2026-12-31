"""Pre-specified intercept-only domain correction to frozen M5 opening probability vectors.
Retrospective, no source price mixing, no feature retraining; earlier fully resolved native outcomes only.
"""
import sys
from pathlib import Path
sys.argv.insert(1,'unused-private-archive')
if not Path(__file__).with_name('m5_opening_horizons.py').exists():sys.path.insert(0,str(Path(__file__).resolve().parent.parent/'m5open1231'))
from m5_opening_horizons import *
from scipy.optimize import minimize
import joblib

def corrected(p,offset):
 logits=np.log(np.clip(p,1e-12,1))+offset
 logits-=logits.max(axis=-1,keepdims=True);q=np.exp(logits)
 return q/q.sum(axis=-1,keepdims=True)
def fit_offset(p,y,classes,penalty=20.):
 targets=(y[:,None]==classes[None,:]).astype(float)
 def fn(b):
  q=corrected(p,b)
  return -float(np.sum(targets*np.log(np.clip(q,1e-12,1))))+.5*penalty*float(b@b), np.sum(q-targets,axis=0)+penalty*b
 result=minimize(fn,np.zeros(len(classes)),method='L-BFGS-B',jac=True)
 assert result.success
 return result.x
def walk(p,y,t,end,classes,minimum=20,maximum=60):
 out=np.full_like(p,np.nan,dtype=float);counts=np.zeros(len(y),int)
 for i in range(len(y)):
  past=np.where((np.arange(len(y))<i)&(end<=t[i]))[0][-maximum:]
  counts[i]=len(past)
  if len(past)<minimum:continue
  out[i]=corrected(p[i],fit_offset(p[past],y[past],classes))
 return out,counts
def issue(p,classes,th):
 k=np.argmax(p,axis=1);d=classes[k]
 return np.where((np.max(p,axis=1)>=th)&(d!=0),d,0)
def metrics(q,p,y,classes,threshold,old):
 base=issue(p,classes,threshold);cand=issue(q,classes,threshold);b=score(base,y);c=score(cand,y);m=(cand!=0)&(base!=0);a=(cand!=0)&(old!=0)
 target=(y[:,None]==classes[None,:]).astype(float)
 return dict(eligible=len(y),base=b,candidate=c,paired_frozen=[int(((cand==y)&m).sum()),int(((base==y)&m).sum()),int(m.sum())],paired_incumbent=[int(((cand==y)&a).sum()),int(((old==y)&a).sum()),int(a.sum())],brier_base=float(np.mean(np.sum((p-target)**2,axis=1))) if len(y) else None,brier_corrected=float(np.mean(np.sum((q-target)**2,axis=1))) if len(y) else None)
if __name__=='__main__':
 bq=native_file('../latest1450/raw/1m.json',60,'1m');bq5=native_file('../latest1450/raw/5m.json',300,'5m');old=incs('../latest1450/all_replay.log')
 result=[]
 for h in (2,3,6):
  f=joblib.load('../m5open1231/shadow_M5_open_'+str(h*5)+'m.joblib');m=f['model'];classes=m.classes_;X,y,t,e=m5_features(bq,bq5,h)
  k=nonoverlap(t,e);X,y,t,e=X[k],y[k],t[k],e[k];p=m.predict_proba(X);q,n=walk(p,y,t,e,classes);base=np.array([old.get(int(v),0) for v in t]);valid=np.isfinite(q).all(axis=1)
  row=dict(horizon=h*5,available=len(y),min_past=20,penalty=20,policy='fixed intercept correction; no hyperparameter tuning',results={})
  for tag,cut in [('all',0),('newer',int(pd.Timestamp('2026-12-31T00:40:00Z').timestamp())),('recent',int(pd.Timestamp('2026-12-31T04:36:00Z').timestamp()))]:
   v=valid&(t>=cut)
   row['results'][tag]=metrics(q[v],p[v],y[v],classes,f['threshold'],base[v])
  result.append(row);print(json.dumps(row),flush=True)
 json.dump(result,open('m5_bias_results.json','w'),indent=2)
