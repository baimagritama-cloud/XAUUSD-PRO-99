"""Research only: domain-separated EVTrade BID training and BiQuote MID holdout.
No production change, no raw archive redistribution, no financial guarantees.
Models fixed before looking at target-source outcomes; output per timeframe/horizon.
"""
import os
os.environ['OMP_NUM_THREADS']='2';os.environ['OPENBLAS_NUM_THREADS']='2';os.environ['MKL_NUM_THREADS']='2'
import json,gzip,zipfile,math,sys,datetime
import numpy as np
import pandas as pd
from sklearn.linear_model import LogisticRegression
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler
from sklearn.ensemble import HistGradientBoostingClassifier
from threadpoolctl import threadpool_limits

ARCHIVE=sys.argv[1]
EV_CUTOFF=int(pd.Timestamp('2026-12-02T00:00:00Z').timestamp())
FRESH_CUTOFF=int(pd.Timestamp('2026-12-30T23:37:00Z').timestamp())
SPECS={'M1':(60,[3,6,12,24]),'M2':(120,[2,6,12,24]),'M3':(180,[3,9,18,24]),'M5':(300,[3,6,12,18]),'M15':(900,[3,6,12,24]),'M30':(1800,[3,6,12,24]),'H1':(3600,[3,6,12,18]),'H4':(14400,[3,6,12,18]),'H8':(28800,[2,4,8,12]),'H12':(43200,[2,4,6,8]),'D1':(86400,[3,6,12,24])}
PCOLS=['o','h','l','c']
def validate(df,step):
 # source-aligned only; no OHLC manufactured; conflicting repeated timestamps dropped.
 df=df[['ts']+PCOLS].copy()
 for k in ['ts']+PCOLS:df[k]=pd.to_numeric(df[k],errors='coerce')
 good=np.isfinite(df).all(axis=1)&(df.ts>0)&(df.ts%step==0)&(df[PCOLS]>0).all(axis=1)&(df.h>=df[['o','c','l']].max(axis=1))&(df.l<=df[['o','c','h']].min(axis=1))
 df=df[good].drop_duplicates().sort_values('ts')
 df=df[~df.ts.duplicated(keep=False)].reset_index(drop=True);df.ts=df.ts.astype('int64')
 return df
def aggregate(b,step,target):
 assert target%step==0
 n=target//step
 b=b.copy();b['bucket']=b.ts//target*target
 g=b.groupby('bucket',sort=True)
 a=g.agg(ts=('ts','min'),last=('ts','max'),count=('ts','size'),o=('o','first'),h=('h','max'),l=('l','min'),c=('c','last')).reset_index()
 a=a[(a.ts==a.bucket)&(a['last']==a.bucket+target-step)&(a['count']==n)]
 return validate(a[['ts']+PCOLS],target)
def archive():
 z=zipfile.ZipFile(ARCHIVE);d={}
 for n in z.namelist():
  if not n.endswith('.json.gz'):continue
  step,yr=n.split('-');step=int(step);yr=int(yr[:4])
  # 2006 excluded: older regime and no need to inflate sample count.
  if yr<2020:continue
  if step not in d:d[step]=[]
  d[step].append(pd.DataFrame(json.loads(gzip.decompress(z.read(n)))))
 return {k:validate(pd.concat(v,ignore_index=True),k) for k,v in d.items()}
def native():
 data={}
 for t,i in [('M1','1m'),('M5','5m'),('M15','15m'),('M30','30m'),('H1','1h'),('H4','4h'),('D1','1d')]:
  q=json.load(open('raw/'+i+'.json'));assert q['symbol']=='XAUUSD' and q['interval']==i
  rows=[dict(ts=int(pd.Timestamp(b['openTime']).timestamp()),o=b['open'],h=b['high'],l=b['low'],c=b['close']) for b in q['bars'] if not b['isOpen']]
  data[t]=validate(pd.DataFrame(rows),SPECS[t][0])
 for t,base in [('M2','M1'),('M3','M1'),('H8','H4'),('H12','H4')]:
  data[t]=aggregate(data[base],SPECS[base][0],SPECS[t][0])
 return data
def features(df,tf,horizon):
 step,windows=SPECS[tf];w=max(windows);df=df.copy()
 gap=df.ts.diff()
 # D1 research uses adjacent observed daily buckets with <=4d gap, no invented bars.
 valid_gap=(gap==step) if tf!='D1' else ((gap>=step)&(gap<=4*step))
 arr=df.c;prev=arr.shift(1);tr=pd.concat([(df.h-df.l),(df.h-prev).abs(),(df.l-prev).abs()],axis=1).max(axis=1)
 scale=tr.rolling(w,min_periods=w).median().replace(0,np.nan)
 f={}
 f['body']=(arr-df.o)/scale;f['wick']=((df[['o','c']].min(axis=1)-df.l)-(df.h-df[['o','c']].max(axis=1)))/scale
 f['range']=(df.h-df.l)/scale;f['loc']=(2*arr-df.h-df.l)/(df.h-df.l).replace(0,np.nan)
 f['gap_open']=(df.o-prev)/scale;f['ret1']=arr.diff()/scale
 for k in windows:
  f['ret'+str(k)]=arr.diff(k)/scale
  f['mean'+str(k)]=(arr-arr.rolling(k).mean())/scale
  f['hi'+str(k)]=(arr-df.h.rolling(k).max())/scale
  f['lo'+str(k)]=(arr-df.l.rolling(k).min())/scale
  f['atr'+str(k)]=tr.rolling(k).mean()/scale
 f['pressure3']=np.sign(arr.diff()).rolling(3).mean()
 f['efficiency']=arr.diff(w).abs()/arr.diff().abs().rolling(w).sum().replace(0,np.nan)
 if tf=='M1': # very short-term wick rejection and local pressure
  f['wick3']=f['wick'].rolling(3).mean();f['body3']=f['body'].rolling(3).mean()
 elif tf=='M2':
  f['pressure6']=np.sign(arr.diff()).rolling(6).mean();f['range3']=f['range'].rolling(3).mean()
 elif tf=='M3':
  f['structure']=(arr.rolling(3).mean()-arr.rolling(9).mean())/scale
 X=pd.DataFrame(f).clip(-12,12)
 # use only closed prefix and complete outcome sequence. No price-level or source volume feature.
 ok=valid_gap.rolling(w,min_periods=w).sum().eq(w)
 for k in range(1,horizon+1):ok &= valid_gap.shift(-k,fill_value=False)
 future=df.c.shift(-horizon)
 if tf in ['M2','M3','M15'] and horizon==1:
  delta=future-df.o.shift(-1);thr=.10*(df.h.shift(-1)-df.l.shift(-1));measurement='body'
 elif tf=='M1':
  delta=future-df.o.shift(-1);thr=.02;measurement='open_proxy_endpoint'
 else:
  delta=future-arr;thr=.02;measurement='prior_close_endpoint'
 y=np.where(delta>thr,1,np.where(delta<-thr,-1,0))
 good=ok & X.notna().all(axis=1) & future.notna()
 # Origin = next candle open (previous candle close), endpoint close. For daily
 # gaps exact next open may be later than prior close; use actual next open.
 origin=df.ts.shift(-1)
 end=df.ts.shift(-horizon)+step
 return X.loc[good].to_numpy(np.float32),y[good.to_numpy()],origin[good].to_numpy(np.int64),end[good].to_numpy(np.int64),measurement
def pred(model,x,threshold=.55):
 if len(x)==0:return np.empty(0,int)
 pro=model.predict_proba(x);classes=model.classes_;best=np.argmax(pro,axis=1);d=classes[best]
 return np.where((np.max(pro,axis=1)>=threshold)&(d!=0),d,0)
def score(p,y):
 m=p!=0;n=m.sum();h=((p==y)&m).sum();return int(h),int(n),len(p)
def wilson(h,n):
 if not n:return 0
 p=h/n;z=1.96
 return (p+z*z/(2*n)-z*math.sqrt(p*(1-p)/n+z*z/(4*n*n)))/(1+z*z/n)
def nonoverlap(t,e):
 keep=[];last=-1
 for i,(a,b) in enumerate(zip(t,e)):
  if a>=last:keep.append(i);last=b
 return np.asarray(keep,int)
# Exact-incumbent error correction trained on earlier settled BiQuote-only
# retrospective pairs, not generic price direction or EV BID transfer.
# Fixed model/threshold before scoring; no neutral relabeling; same issued
# coverage. Research only. No activation without independent forward proof.
inc={}
for l in open('all_replay.log'):
    if l.startswith('CASE '):
        a=l.split();inc[a[1],int(pd.Timestamp(a[2]).timestamp())]=int(a[4])
data=native()
midcut=int(pd.Timestamp('2026-12-31T00:40:00Z').timestamp())
newcut=int(pd.Timestamp('2026-12-31T02:36:00Z').timestamp())
results=[]
for tf in SPECS:
  for h in ([1,2,3,6] if tf=='M5' else [1]):
    x,y,t,end,measurement=features(data[tf],tf,h)
    # select incumbent-issued first, then orient and enforce separate
    # nonoverlap per horizon; never omit a losing issued outcome.
    old=np.array([inc.get((tf,int(i)),0) for i in t])
    mask=old!=0;x,y,t,end,old=x[mask],y[mask],t[mask],end[mask],old[mask]
    ix=nonoverlap(t,end);x,y,t,end,old=x[ix],y[ix],t[ix],end[ix],old[ix]
    if not len(y):continue
    # Compact relative OHLC features: signed current candle body, wick,
    # close location and one-bar return oriented relative to existing forecast.
    z=np.column_stack((x[:,[0,1,3,5]]*old[:,None],x[:,2],old))
    label=y*old
    alt=old.copy();train_counts=[];last=-1000;model=None
    for i in range(len(y)):
        if t[i]<midcut:continue
        eligible=np.where(end<=t[i])[0];eligible=eligible[eligible<i]
        if len(eligible)<30:continue
        if model is None or len(eligible)-last>=10:
            ids=eligible[-180:]
            if len(np.unique(label[ids]))<2:continue
            model=make_pipeline(StandardScaler(),LogisticRegression(C=.10,max_iter=200))
            model.fit(z[ids],label[ids]);last=len(eligible)
        pro=model.predict_proba(z[i:i+1])[0];classes=model.classes_
        opp=float(pro[np.where(classes==-1)[0][0]]) if -1 in classes else 0.
        # Only when historical error-specific model predicts opposite .57+.
        if opp>=.57 and opp>=max(pro):alt[i]=-old[i]
        train_counts.append(len(eligible))
    def metrics(a):
        n=int(a.sum());change=a&(old!=alt)
        return dict(issued=n,inc=int(((old==y)&a).sum()),alt=int(((alt==y)&a).sum()),changes=int(change.sum()),changed_inc=int(((old==y)&change).sum()),changed_alt=int(((alt==y)&change).sum()))
    result=dict(tf=tf,h=h,measurement=measurement,first_validation=metrics((t>=midcut)&(t<newcut)),new_holdout=metrics(t>=newcut),earliest_training=min(train_counts) if train_counts else 0,latest_training=max(train_counts) if train_counts else 0)
    results.append(result);print(json.dumps(result))
json.dump(results,open('exact_core_error_results.json','w'),indent=2)
