"""Exploratory M5 independent horizon ablation: remove opening-gap feature after prospective error review.
Only EV BID training, frozen BiQuote MID replay for exploratory comparison; never promotion from reused audit data.
"""
from pathlib import Path
import sys
if not Path(__file__).with_name('m5_opening_horizons.py').exists():sys.path.insert(0,str(Path(__file__).resolve().parent.parent/'m5open1231'))
from m5_opening_horizons import *
import joblib

def without_gap(x):
 # m5_features appends open_gap, hour_sin, hour_cos in that order.
 assert x.ndim==2 and x.shape[1]>3
 return np.concatenate((x[:,:-3],x[:,-2:]),axis=1)
if __name__=='__main__':
 ev=archive()[60];ev5=aggregate(ev,60,300)
 bq=native_file('../latest1430/raw/1m.json',60,'1m');bq5=native_file('../latest1430/raw/5m.json',300,'5m');old=incs('../latest1430/all_replay.log');result=[]
 for h in [2,3,6]:
  X,y,t,e=m5_features(ev,ev5,h);keep=nonoverlap(t,e);X,y,t,e=without_gap(X[keep]),y[keep],t[keep],e[keep];c1=int(.70*len(y));c2=int(.85*len(y));tr=np.where((np.arange(len(y))<c1)&(e<=t[c1]))[0];va=np.where((np.arange(len(y))>=c1)&(np.arange(len(y))<c2)&(e<=t[c2]))[0];te=np.arange(c2,len(y))
  models={'ridge':make_pipeline(StandardScaler(),LogisticRegression(C=.12,max_iter=200)),'boost':HistGradientBoostingClassifier(max_iter=80,learning_rate=.045,max_leaf_nodes=12,min_samples_leaf=80,l2_regularization=18,early_stopping=False,random_state=31)}
  choices=[]
  for name,m in models.items():
   m.fit(X[tr],y[tr])
   for th in [.4,.45,.5,.55,.6,.65]:
    v=score(pred(m,X[va],th),y[va]);ok=v[1]>=30 and v[1]>=.35*len(va);choices.append((ok,wilson(v[0],v[1]),-th,name,th,v,m))
  qual,_,_,name,th,v,m=max(choices,key=lambda a:a[:5]);test=score(pred(m,X[te],th),y[te]);bx,by,bt,be=m5_features(bq,bq5,h)
  original=joblib.load('../m5open1231/shadow_M5_open_'+str(h*5)+'m.joblib')
  row=dict(horizon_minutes=h*5,train=len(tr),validation=v,archive_holdout=test,model=name,threshold=th,bq=[])
  for tag,a,b in [('all',0,2**62),('newer',int(pd.Timestamp('2026-12-31T00:40:00Z').timestamp()),2**62),('recent',int(pd.Timestamp('2026-12-31T04:36:00Z').timestamp()),2**62),('after0640',int(pd.Timestamp('2026-12-31T06:40:00Z').timestamp()),2**62)]:
   k=np.where((bt>=a)&(bt<b))[0];k=k[nonoverlap(bt[k],be[k])];p=pred(m,without_gap(bx[k]),th);actual=by[k];base=np.array([old.get(int(t),0) for t in bt[k]]);prior=pred(original['model'],bx[k],original['threshold']);pair=(base!=0)&(p!=0);pair_old=(prior!=0)&(p!=0);n=int(pair.sum());ch=int(((p==actual)&pair).sum());inc=int(((base==actual)&pair).sum());row['bq'].append(dict(tag=tag,all=score(p,actual),paired_incumbent=[ch,inc,n],paired_opening=[int(((p==actual)&pair_old).sum()),int(((prior==actual)&pair_old).sum()),int(pair_old.sum())],pass57=bool(qual and v[0]>=.57*v[1] and test[1]>=30 and test[0]>=.57*test[1] and n>=30 and ch>=.57*n and ch>inc and wilson(ch,n)>.5)))
  result.append(row);joblib.dump(dict(model=m,threshold=th,frame='M5',horizon_minutes=h*5,policy='opening context feature ablation: exclude open gap'),f'shadow_M5_nogap_{h*5}m.joblib')
  print(json.dumps(row),flush=True)
 json.dump(result,open('m5_nogap_results.json','w'),indent=2)
