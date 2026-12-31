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
# Every feature is taken from bars whose close <= origin. Use normalized features
# and time-of-day only; no target history is mixed into source training.
def context_features(df,step):
    r=df.copy()
    c=r.c
    tr=pd.concat([r.h-r.l,(r.h-c.shift()).abs(),(r.l-c.shift()).abs()],axis=1).max(axis=1)
    a=tr.rolling(14,min_periods=14).median().replace(0,np.nan)
    ret=c.diff()
    out=pd.DataFrame({'closed':r.ts+step,'trend3':c.diff(3)/a,'trend10':c.diff(10)/a,
      'ema_gap':(c.ewm(span=5,adjust=False).mean()-c.ewm(span=13,adjust=False).mean())/a,
      'pressure':np.sign(ret).rolling(6).mean(),'squeeze':tr.rolling(4).mean()/a,
      'location':(c-r.l.rolling(8).min())/(r.h.rolling(8).max()-r.l.rolling(8).min()).replace(0,np.nan),
      'eff':c.diff(10).abs()/ret.abs().rolling(10).sum().replace(0,np.nan)})
    # no stale higher-frame records at origin; no fake continuation across gaps
    return out
CTX={'M1':['M5','M15','H1'],'M2':['M5','M15','H1'],'M3':['M5','M15','H1'],'M5':['M15','M30','H1'],'M15':['M30','H1','H4'],'M30':['H1','H4'],'H1':['H4','D1'],'H4':['H12','D1'],'H8':['D1'],'H12':['D1'],'D1':[]}
def contextual(data,tf,h):
    x,y,t,end,measurement=features(data[tf],tf,h)
    xx=pd.DataFrame(x)
    xx['hour_sin']=np.sin(2*np.pi*(t%86400)/86400)
    xx['hour_cos']=np.cos(2*np.pi*(t%86400)/86400)
    for ctx in CTX[tf]:
        step=SPECS[ctx][0]
        cf=context_features(data[ctx],step)
        a=pd.merge_asof(pd.DataFrame({'origin':t}),cf,left_on='origin',right_on='closed',direction='backward',tolerance=step*2)
        vals=a.drop(columns=['origin','closed']).clip(-12,12)
        for col in vals:xx[ctx+'_'+col]=vals[col].to_numpy()
    # Tree can handle NaN; missing context remains unavailable rather than fabricated.
    return xx.to_numpy(np.float32),y,t,end,measurement

# A separate error-driven adaptation to each source, learned only from settled
# outcomes. Multiclass correction avoids learning bullish/bearish exclusively.
# Never mixes raw prices or relabels neutral. Fixed parameters chosen before evaluation.
def softmax(z):
    z=z-np.max(z);a=np.exp(np.clip(z,-60,0));return a/a.sum()
def base_logits(m,x):
    if len(x)==0:return np.zeros((0,3))
    p=m.predict_proba(x); a=np.zeros((len(x),3))+1e-6
    for i,k in enumerate(m.classes_):a[:,int(k)+1]=p[:,i]
    return np.log(np.clip(a,1e-5,1))
def online(m,x,y,t,end,threshold,lr=.035,reg=.015):
    # Base features normalized to fixed bounded relative features; no real
    # future price data or price level. Correct intercept and four causal
    # source-independent base summaries on top of frozen multiclass scores.
    z=base_logits(m,x)
    if not len(y):return np.zeros(0,int),np.zeros(0)
    q=np.column_stack([np.ones(len(x)),np.nan_to_num(x[:,0],nan=0),np.nan_to_num(x[:,1],nan=0),np.nan_to_num(x[:,2],nan=0),z[:,2]-z[:,0]])
    q=np.clip(q,-3,3)
    W=np.zeros((3,q.shape[1]));issued=np.zeros(len(y),int);confidence=np.zeros(len(y))
    j=0
    for i in range(len(y)):
        while j<i and end[j]<=t[i]:
            # Re-evaluate settled historical origin with current state, update
            # only from that outcome; never used to change the already locked prediction.
            u=softmax(z[j]+W@q[j]);u[int(y[j])+1]-=1
            W=(1-lr*reg)*W-lr*np.outer(u,q[j])
            W=np.clip(W,-1.5,1.5);j+=1
        p=softmax(z[i]+W@q[i]);k=int(np.argmax(p))
        confidence[i]=p[k]
        if k!=1 and p[k]>=threshold:issued[i]=k-1
    return issued,confidence
ev=archive();bq=native();e={}
for t,(step,_) in SPECS.items():
    if step in ev:e[t]=ev[step]
    else:
        base={'M2':60,'M3':60,'M30':900,'H8':14400,'H12':14400}[t]
        e[t]=aggregate(ev[base],base,step)
inc={}
for l in open('incumbent.log'):
    if l.startswith('CASE '):
        x=l.split();inc[x[1],int(pd.Timestamp(x[2]).timestamp())]=int(x[4])
res=[]
for tf in SPECS:
  for h in ([2,3,6] if tf=='M5' else [1]):
    x,y,t,end,measurement=contextual(e,tf,h)
    ix=nonoverlap(t,end);x,y,t,end=x[ix],y[ix],t[ix],end[ix]
    if len(y)<90:continue
    c1=int(len(y)*.70);c2=int(len(y)*.85)
    train=np.where((np.arange(len(y))<c1)&(end<t[c1]))[0]
    valid=np.where((np.arange(len(y))>=c1)&(np.arange(len(y))<c2)&(end<t[c2]))[0]
    test=np.arange(c2,len(y))
    if len(train)>100000:train=train[np.linspace(0,len(train)-1,100000,dtype=int)]
    if len(np.unique(y[train]))<2:continue
    m=HistGradientBoostingClassifier(max_iter=65,learning_rate=.045,max_leaf_nodes=15,min_samples_leaf=80 if len(train)>1000 else 20,l2_regularization=20,early_stopping=False,random_state=94)
    m.fit(x[train],y[train])
    v0,vc=online(m,x[valid],y[valid],t[valid],end[valid],0.)
    choices=[]
    for th in [.40,.45,.50,.55,.60,.65]:
        s=score(np.where(vc>=th,v0,0),y[valid])
        if s[1]>=30 and s[1]>=.35*len(valid):choices.append((wilson(s[0],s[1]),-th,th,s))
    th=max(choices)[2] if choices else .40
    vs=score(np.where(vc>=th,v0,0),y[valid])
    ep,_=online(m,x[test],y[test],t[test],end[test],th)
    et=score(ep,y[test]);eb=score(pred(m,x[test],th),y[test])
    bx,by,bt,be,_=contextual(bq,tf,h);ix=nonoverlap(bt,be);bx,by,bt,be=bx[ix],by[ix],bt[ix],be[ix]
    mask=bt>=EV_CUTOFF;bx,by,bt,be=bx[mask],by[mask],bt[mask],be[mask]
    pp,_=online(m,bx,by,bt,be,th);full=score(pp,by);fb=score(pred(m,bx,th),by)
    old=np.array([inc.get((tf,int(t)),0) for t in bt]);pair=(pp!=0)&(old!=0)
    pn=int(pair.sum());ph=int(((pp==by)&pair).sum());bh=int(((old==by)&pair).sum())
    gate=bool(choices and vs[0]>=.6*vs[1] and et[1]>=30 and et[0]>=.6*et[1] and et[1]>=.35*et[2] and pn>=30 and ph>=.6*pn and ph>bh and wilson(ph,pn)>.5 and full[1]>=.35*full[2])
    row=dict(tf=tf,h=h,measurement=measurement,threshold=th,valid=vs,archive_adaptive=et,archive_fixed=eb,biquote_adaptive=full,biquote_fixed=fb,paired=[ph,bh,pn],wilson=round(wilson(ph,pn),3),screen=gate)
    res.append(row);print(json.dumps(row),flush=True)
json.dump(res,open('target_residual_results.json','w'),indent=2)
