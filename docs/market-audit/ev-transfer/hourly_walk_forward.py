"""Offline research: D1 hourly slot-body direction (not D1 session direction).
EVTrade BID and native BiQuote MID are source-separated; no raw files emitted.
Model per exact UTC-clock lead 1..23, each training row settles before its fit cutoff.
CLI: python hourly_walk_forward.py EVTRADE.zip BIQUOTE-H1.json [output.json]
"""
import argparse, gzip, json, zipfile, math
import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler
from sklearn.pipeline import make_pipeline
from threadpoolctl import threadpool_limits
H=3600
CUTOFF_TRAIN=int(pd.Timestamp('2026-08-01T00:00:00Z').timestamp())
CUTOFF_VALID=int(pd.Timestamp('2026-10-01T00:00:00Z').timestamp())
CUTOFF_EV_END=int(pd.Timestamp('2026-12-02T00:00:00Z').timestamp())
# Frozen threshold grid/coverage before scoring test. No tuning on target-source data.
THRESHOLDS=(.40,.45,.50,.55,.60,.65,.70)
def sanitize(x):
    a=x[['ts','o','h','l','c']].copy()
    a=a.astype(float)
    a=a[np.isfinite(a).all(axis=1)&(a.ts%H==0)&(a.ts>0)&(a[['o','h','l','c']]>0).all(axis=1)&(a.h>=a[['o','c','l']].max(axis=1))&(a.l<=a[['o','c','h']].min(axis=1))]
    a=a.drop_duplicates().sort_values('ts')
    a=a[~a.ts.duplicated(keep=False)].reset_index(drop=True)
    a.ts=a.ts.astype('int64')
    return a
def read(archive,bq):
    with zipfile.ZipFile(archive) as z:
        ev=sanitize(pd.DataFrame(json.loads(gzip.decompress(z.read('3600-2026.json.gz')))))
    q=json.load(open(bq));assert q['symbol']=='XAUUSD' and q['interval']=='1h'
    bq=sanitize(pd.DataFrame([dict(ts=int(pd.Timestamp(b['openTime']).timestamp()),o=b['open'],h=b['high'],l=b['low'],c=b['close']) for b in q['bars'] if b['isOpen'] is False]))
    return ev,bq
def label(x):
    return np.where(x>.15,1,np.where(x<-.15,-1,0)).astype(int)
def construct(b,h):
    t=b.ts.to_numpy(); c=b.c; o=b.o; hi=b.h; lo=b.l
    tr=pd.concat([hi-lo,(hi-c.shift()).abs(),(lo-c.shift()).abs()],axis=1).max(axis=1)
    atr=tr.rolling(14,min_periods=14).mean()
    short=tr.rolling(4,min_periods=4).mean()
    # Match existing H1 state eligibility and enforce exact contiguous future path.
    ok=(b.ts+H-b.ts.shift(23)<=36*H)&(b.ts+H-b.ts.shift(3)<=6*H)&(atr>.02)
    g=(b.ts.diff()==H)
    for j in range(1,h+2):ok &= g.shift(-j,fill_value=False)
    origin=t+H
    target_t=origin+h*H
    f={}
    f['body']=(c-o)/atr;f['range']=(hi-lo)/atr
    f['loc']=(2*c-hi-lo)/(hi-lo).replace(0,np.nan)
    f['wick']=((pd.concat([o,c],axis=1).min(axis=1)-lo)-(hi-pd.concat([o,c],axis=1).max(axis=1)))/atr
    f['body4']=f['body'].rolling(4).mean();f['body_std']=f['body'].rolling(8).std()
    f['vol4']=short/atr
    for k in (1,3,6,12,23):
        f['ret'+str(k)]=c.diff(k)/atr
    for k in (4,8,12,24):
        f['dist_hi'+str(k)]=(c-hi.rolling(k).max())/atr
        f['dist_lo'+str(k)]=(c-lo.rolling(k).min())/atr
        f['eff'+str(k)]=c.diff(k-1).abs()/c.diff().abs().rolling(k-1).sum().replace(0,np.nan)
        f['press'+str(k)]=np.sign(c.diff()).rolling(k).mean()
    for k in (4,8,16):
        f['range_delta'+str(k)]=tr.rolling(k).mean()/atr
    # Clock features known at issue. These are UTC/time-zone covariates only, not a provider session-open claim.
    for prefix,clock in [('origin',origin),('target',target_t)]:
        for zone,name in [('UTC','utc'),('Europe/London','ldn'),('America/New_York','ny')]:
            dt=pd.DatetimeIndex(pd.to_datetime(clock,unit='s',utc=True)).tz_convert(zone)
            hour=dt.hour.to_numpy()
            f[prefix+'_'+name+'_sin']=np.sin(2*np.pi*hour/24);f[prefix+'_'+name+'_cos']=np.cos(2*np.pi*hour/24)
        f[prefix+'_dow_sin']=np.sin(2*np.pi*dt.dayofweek.to_numpy()/7);f[prefix+'_dow_cos']=np.cos(2*np.pi*dt.dayofweek.to_numpy()/7)
    X=pd.DataFrame(f).clip(-12,12)
    body=(c.shift(-h-1)-o.shift(-h-1))/atr
    close_delta=(c.shift(-h-1)-c)/atr
    good=ok & X.notna().all(axis=1)&body.notna()
    # Target index must exactly match target UTC; don't bridge closures/data gaps.
    assert np.all(b.ts.shift(-h-1)[good].to_numpy()==target_t[good])
    rows=pd.DataFrame(dict(origin=origin[good],target=target_t[good],settled=target_t[good]+H,current_body=label(f['body'][good].to_numpy()),y=label(body[good].to_numpy()),close_delta=close_delta[good].to_numpy(),atr=atr[good].to_numpy()))
    return X[good].to_numpy(),rows.reset_index(drop=True)
def wilson(k,n):
    if not n:return None
    p=k/n;z=1.96
    return (p+z*z/(2*n)-z*math.sqrt(p*(1-p)/n+z*z/(4*n*n)))/(1+z*z/n)
def base_clock(rows,train):
    y=train.y.to_numpy();all_major=int(np.bincount(y+1,minlength=3).argmax()-1)
    clock=(train.target//H)%24
    by={}
    for hr in range(24):
        v=y[clock==hr]
        by[hr]=int(np.bincount(v+1,minlength=3).argmax()-1) if len(v)>=10 else all_major
    return np.asarray([by[int(t//H%24)] for t in rows.target])
def predict(model,x):
    if not len(x):return np.empty(0,int),np.empty(0)
    p=model.predict_proba(x);i=p.argmax(axis=1)
    return model.classes_[i],p[np.arange(len(i)),i]
def score(rows,train,p,prob,th):
    y=rows.y.to_numpy();k=prob>=th;clock=base_clock(rows,train);persist=rows.current_body.to_numpy()
    n=int(k.sum());hits=int((k&(y==p)).sum())
    # Directional forecasts (bullish/bearish) track explicitly; sideways doesn't inflate direction-only score.
    directional=k&(p!=0);nd=int(directional.sum());hd=int((directional&(p==y)).sum())
    # compare direction on exact same issued rows; all-class score includes real sideways class
    return dict(eligible=len(rows),issued=n,hits=hits,coverage=n/max(1,len(rows)),accuracy=hits/n if n else None,
                wilson_low=wilson(hits,n),persistence=int((k&(persist==y)).sum()),clock_majority=int((k&(clock==y)).sum()),
                directional=nd,directional_hits=hd,directional_accuracy=hd/nd if nd else None,
                directional_persistence=int((directional&(persist==y)).sum()),directional_clock=int((directional&(clock==y)).sum()),
                all_forced_hits=int((p==y).sum()),all_persistence_hits=int((persist==y).sum()),all_clock_hits=int((clock==y).sum()))
def run(ev,bq):
    result=[]
    for h in range(1,24):
        X,m=construct(ev,h);B,b=construct(bq,h)
        ti=np.where(m.settled<=CUTOFF_TRAIN)[0]
        va=np.where((m.origin>=CUTOFF_TRAIN)&(m.settled<=CUTOFF_VALID))[0]
        te=np.where((m.origin>=CUTOFF_VALID)&(m.settled<=CUTOFF_EV_END))[0]
        assert not np.any(m.settled.iloc[ti]>CUTOFF_TRAIN)
        assert not np.any(m.settled.iloc[va]>CUTOFF_VALID)
        if len(b):assert np.all(b.origin>=CUTOFF_EV_END)
        item={'lead':h,'train':len(ti),'validation_eligible':len(va),'test_eligible':len(te),'biquote_eligible':len(b)}
        if min(len(ti),len(va))<30 or len(np.unique(m.y.iloc[ti]))<2:
            item['status']='NO FIT / no qualified continuous horizon';result.append(item);print(json.dumps(item),flush=True);continue
        models={
            'ridge':lambda:make_pipeline(StandardScaler(),LogisticRegression(C=.10,max_iter=400,random_state=37)),
            'hour_regime':lambda:HistGradientBoostingClassifier(max_iter=80,max_leaf_nodes=12,min_samples_leaf=45,l2_regularization=20,learning_rate=.045,random_state=37,early_stopping=False)
        }
        selections=[]
        for name,make in models.items():
            estimator=make().fit(X[ti],m.y.iloc[ti])
            p,prob=predict(estimator,X[va])
            for threshold in THRESHOLDS:
                z=score(m.iloc[va],m.iloc[ti],p,prob,threshold)
                if z['issued']>=30 and z['coverage']>=.35:
                    # Prefer models that improve both matched baselines in the validation split.
                    gain=z['hits']-max(z['persistence'],z['clock_majority'])
                    selections.append((z['accuracy'], gain/z['issued'],z['coverage'],name,threshold,z))
        if not selections:
            item['status']='NO VALIDATION COVERAGE';result.append(item);print(json.dumps(item),flush=True);continue
        _,_,_,name,th,v=max(selections,key=lambda a:a[:3])
        refit=np.r_[ti,va]  # all target closes strictly within prior cutoff
        model=models[name]().fit(X[refit],m.y.iloc[refit]);p1,q1=predict(model,X[te]);p2,q2=predict(model,B)
        evtest=score(m.iloc[te],m.iloc[refit],p1,q1,th)
        # Freeze same model after Oct. No adaptation using BiQuote.
        bqtest=score(b,m.iloc[refit],p2,q2,th)
        def gate(a):
            return a['issued']>=30 and a['coverage']>=.35 and (a['accuracy'] or 0)>=.6 and (a['wilson_low'] or 0)>.5 and a['hits']>max(a['persistence'],a['clock_majority']) and a['directional']>=30 and (a['directional_accuracy'] or 0)>=.6
        item.update(status='PASS_RESEARCH_ONLY' if all(gate(a) for a in [v,evtest,bqtest]) else 'FAIL_RESEARCH_SCREEN',model=name,threshold=th,validation=v,archive_holdout=evtest,biquote_holdout=bqtest)
        result.append(item);print(json.dumps(item),flush=True)
    return result
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('archive');p.add_argument('biquote');p.add_argument('output',nargs='?',default='hourly_results.json');a=p.parse_args()
    ev,bq=read(a.archive,a.biquote)
    with threadpool_limits(limits=2):r=run(ev,bq)
    with open(a.output,'w') as f:json.dump(dict(ev_rows=len(ev),biquote_rows=len(bq),results=r),f,indent=2)
