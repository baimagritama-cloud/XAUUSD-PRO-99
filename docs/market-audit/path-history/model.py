"""Historical OHLC path research only. Strict=/original geometry+budget; WIDE/exploratory unrestricted zone widths, NEVER production. Unknown order not inferred."""
import os
os.environ['OMP_NUM_THREADS']='2';os.environ['OPENBLAS_NUM_THREADS']='2';os.environ['MKL_NUM_THREADS']='2'
import sys,json,math,pathlib
import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler
from sklearn.metrics import brier_score_loss
from threadpoolctl import threadpool_limits

TF={'M3':180,'M5':300,'M15':900}
def load(name):
    p=pathlib.Path(name)
    if p.stat().st_size==0:return np.empty((0,33))
    return np.atleast_2d(np.loadtxt(p,delimiter=',',usecols=range(1,34)))
# after removing TF col: ts,nearest,first,fd,fu, allowD,allowU, features...
def pair_score(x,p,which):
    if which=='first':
        valid=np.isin(x[:,2],[-1,1]);known=x[:,2]!=9
        hit=(p==x[:,2])&valid
        base=(x[:,1]==x[:,2])&valid
    else:
        y=np.where(p<0,x[:,3],x[:,4]);yb=np.where(x[:,1]<0,x[:,3],x[:,4])
        known=y>=0;valid=known&(yb>=0)
        hit=y==1;base=yb==1
    b=valid&(p!=0)&(x[:,1]!=0)
    return {'rows':len(x),'issued':int((p!=0).sum()),'known_issued':int((known&(p!=0)).sum()),
        'hit_issued':int((hit&(p!=0)).sum()),'paired':[int((hit&b).sum()),int((base&b).sum()),int(b.sum())],
        'verified_first_issued':int((valid&(p!=0)).sum()) if which=='first' else None,
        'unknown_issued':int((~known&(p!=0)).sum())}
def predict_first(m,x,threshold):
    prob=m.predict_proba(x[:,7:]);idx=prob.argmax(axis=1);d=m.classes_[idx].astype(int)
    return np.where(prob.max(axis=1)>=threshold,d,0)
def predict_full(m,x,threshold):
    pred=[]
    for i,side in enumerate([-1,1]):
        mm=m[i]
        y=mm.predict_proba(x[:,7:])[:,list(mm.classes_).index(1)]
        y=np.where(x[:,5+i]==1,y,-1)
        pred.append(y)
    prob=np.array(pred).T;i=prob.argmax(axis=1)
    return np.where(prob.max(axis=1)>=threshold,np.where(i==0,-1,1),0)
def wilson(h,n):
    if not n:return 0.
    p=h/n;z=1.96
    return (p+z*z/2/n-z*math.sqrt(p*(1-p)/n+z*z/4/n/n))/(1+z*z/n)
def model_factory(name):
    return make_pipeline(StandardScaler(),LogisticRegression(max_iter=300,C=.1)) if name=='ridge' else HistGradientBoostingClassifier(max_iter=60,max_leaf_nodes=10,min_samples_leaf=30,l2_regularization=15,learning_rate=.05,early_stopping=False,random_state=2026)
def fit(x,which,name):
    if which=='first':
        y=x[:,2];sel=np.isin(y,[-1,1])
        if np.unique(y[sel]).size<2 or sel.sum()<60:return None
        m=model_factory(name);m.fit(x[sel,7:],y[sel]);return m
    model=[]
    for c in [3,4]:
        y=x[:,c];sel=y>=0
        if np.unique(y[sel]).size<2 or sel.sum()<60 or (y[sel]==1).sum()<10:return None
        m=model_factory(name);m.fit(x[sel,7:],y[sel]);model.append(m)
    return model
def cohort_counts(x):
    return {'rows':len(x),'first_down':int((x[:,2]==-1).sum()),'first_up':int((x[:,2]==1).sum()),'first_none':int((x[:,2]==0).sum()),'first_unknown':int((x[:,2]==9).sum()),
      'any_budget':int(((x[:,5]+x[:,6])>0).sum()),'full_down_hit':int((x[:,3]==1).sum()),'full_up_hit':int((x[:,4]==1).sum()),
      'full_down_unknown':int((x[:,3]==-1).sum()),'full_up_unknown':int((x[:,4]==-1).sum())}

def compare(x,y,tf,which):
    # EV chronologically separate windows by clock; test never used for selection.
    if len(x)<100:return {'status':'NOT_QUALIFIED_HISTORY_CASES','history':cohort_counts(x),'biquote':cohort_counts(y)}
    c1=int(.70*len(x));c2=int(.85*len(x));step=TF[tf]
    tr=x[(x[:,0]+step)<=x[c1,0]]
    va=x[(x[:,0]>=x[c1,0])&((x[:,0]+step)<=x[c2,0])]
    te=x[x[:,0]>=x[c2,0]]
    if min(len(tr),len(va),len(te))<30:return {'status':'NOT_QUALIFIED_SPLIT','history':cohort_counts(x),'biquote':cohort_counts(y)}
    pred=predict_first if which=='first' else predict_full
    choices=[]
    with threadpool_limits(limits=2):
      for name in ('ridge','boost'):
        m=fit(tr,which,name)
        if m is None:continue
        for th in ([.50,.55,.60,.65] if which=='first' else [.45,.50,.55,.60]):
            p=pred(m,va,th);v=pair_score(va,p,which);h,b,n=v['paired']
            # Keep coverage >=35%, paired >=30; no post hoc thresholds on report/test.
            ok=n>=30 and v['issued']>=.35*len(va)
            choices.append((bool(ok),wilson(h,n),h-b,-th,name,th,m,v))
    if not choices:return {'status':'NOT_QUALIFIED_TRAIN','history':cohort_counts(x),'biquote':cohort_counts(y)}
    ok,_,_,_,name,th,m,v=max(choices,key=lambda v:v[:6])
    a=pair_score(te,pred(m,te,th),which);bq=pair_score(y,pred(m,y,th),which) if len(y) else pair_score(y,np.empty(0),which)
    ah,ab,an=a['paired'];bh,bb,bn=bq['paired']
    passed=bool(ok and an>=30 and ah>=.60*an and ah>ab and wilson(ah,an)>.5 and a['issued']>=.35*len(te) and bn>=30 and bh>=.60*bn and bh>bb and wilson(bh,bn)>.5 and bq['issued']>=.35*len(y))
    return {'status':'RESEARCH_PASS_NOT_PRODUCTION' if passed else 'NOT_QUALIFIED','training':len(tr),'holdout_clock':int(te[0,0]),'model':name,'threshold':th,'validation':v,'archive_holdout':a,'archive_wilson':round(wilson(ah,an),3),'biquote_holdout':bq,'biquote_wilson':round(wilson(bh,bn),3),'history':cohort_counts(x),'biquote':cohort_counts(y)}
result={}
for mode in ('','WIDE_'):
  for tf in TF:
    x=load(mode+'EV_'+tf+'.csv');y=load(mode+'BQ_'+tf+'.csv')
    for which in ('first','full'):
      # Production geometry strict full path only; strict first-order audit separate; wide never production.
      xx=x[((x[:,5]+x[:,6])>0)] if which=='full' else x
      yy=y[((y[:,5]+y[:,6])>0)] if which=='full' else y
      k=(mode or 'STRICT_')+tf+'_'+which
      r=compare(xx,yy,tf,which)
      result[k]=r;print(k,json.dumps(r),flush=True)
json.dump(result,open('path_research_results.json','w'),indent=2)
