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

# Different treatment of genuinely earlier lower-frame candles: all closed
# by origin, no target candle information. Model uses intrabar microstructure
# on top of higher-frame context; source-specific normalized scale.
LOWER={'M2':'M1','M3':'M1','M5':'M1','M15':'M5','M30':'M5','H1':'M15','H4':'H1','H8':'H4','H12':'H4','D1':'H4'}
def micro(data,tf,h):
    x,y,t,end,measurement=contextual(data,tf,h)
    if tf not in LOWER:return x,y,t,end,measurement
    lo=LOWER[tf];d=data[lo].copy();step=SPECS[lo][0];target=SPECS[tf][0];width=target//step
    c=d.c;ret=c.diff();tr=pd.concat([d.h-d.l,(d.h-c.shift()).abs(),(d.l-c.shift()).abs()],axis=1).max(axis=1)
    atr=tr.rolling(24,min_periods=12).median().replace(0,np.nan)
    body=(c-d.o)/atr;wick=((d[['o','c']].min(axis=1)-d.l)-(d.h-d[['o','c']].max(axis=1)))/atr
    loc=(2*c-d.h-d.l)/(d.h-d.l).replace(0,np.nan)
    f={'ts':d.ts+step,'ret1':ret/atr,'wick1':wick,'loc1':loc,'body1':body}
    for k in sorted(set([max(2,width),max(3,width*2),max(4,width*3)])):
        f[f'pressure{k}']=body.rolling(k).mean()
        f[f'wick{k}']=wick.rolling(k).mean()
        f[f'loc{k}']=loc.rolling(k).mean()
        f[f'vol{k}']=tr.rolling(k).mean()/atr
        f[f'speed{k}']=c.diff(k)/atr
        f[f'eff{k}']=c.diff(k).abs()/ret.abs().rolling(k).sum().replace(0,np.nan)
        f[f'up{k}']=(ret>0).rolling(k).mean()
        f[f'distHigh{k}']=(c-d.h.rolling(k).max())/atr
        f[f'distLow{k}']=(c-d.l.rolling(k).min())/atr
    q=pd.DataFrame(f);q['complete']=d.ts.diff().eq(step).rolling(max(4,width*3)).sum().eq(max(4,width*3))
    # Origin is boundary of actual target frame: no lower bar > origin.
    j=pd.merge_asof(pd.DataFrame({'origin':t}),q,left_on='origin',right_on='ts',direction='backward',tolerance=step)
    lower=j.drop(columns=['origin','ts','complete']).clip(-12,12)
    # Missing or discontinuous lower data left missing, lower model abstains rather than extrapolating.
    complete=(j['ts']==j['origin'])&j['complete'].fillna(False)&lower.notna().all(axis=1)
    good=complete.to_numpy()
    return np.concatenate([x[good],lower.to_numpy(np.float32)[good]],axis=1),y[good],t[good],end[good],measurement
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
for tf in LOWER:
  for h in ([2,3,6] if tf=='M5' else [1]):
    x,y,t,end,measurement=micro(e,tf,h)
    ix=nonoverlap(t,end);x,y,t,end=x[ix],y[ix],t[ix],end[ix]
    if len(y)<90:
        print('UNTESTABLE',tf,h,len(y),flush=True);continue
    c1=int(len(y)*.70);c2=int(len(y)*.85)
    train=np.where((np.arange(len(y))<c1)&(end<t[c1])&(y!=0))[0]
    valid=np.where((np.arange(len(y))>=c1)&(np.arange(len(y))<c2)&(end<t[c2]))[0]
    test=np.arange(c2,len(y))
    if len(train)>100000:train=train[np.linspace(0,len(train)-1,100000,dtype=int)]
    if len(np.unique(y[train]))<2:continue
    model=HistGradientBoostingClassifier(max_iter=100,learning_rate=.04,max_leaf_nodes=15,min_samples_leaf=70 if len(train)>1000 else 20,l2_regularization=20,early_stopping=False,random_state=83)
    model.fit(x[train],y[train])
    choices=[]
    for th in [.50,.52,.54,.56,.58,.60,.62]:
        z=score(pred(model,x[valid],th),y[valid])
        if z[1]>=30 and z[1]>=.35*len(valid):choices.append((wilson(z[0],z[1]),-th,th,z))
    th=max(choices)[2] if choices else .50
    v=score(pred(model,x[valid],th),y[valid])
    et=score(pred(model,x[test],th),y[test])
    bx,by,bt,be,_=micro(bq,tf,h)
    ix=nonoverlap(bt,be);bx,by,bt,be=bx[ix],by[ix],bt[ix],be[ix]
    mask=bt>=EV_CUTOFF;bx,by,bt,be=bx[mask],by[mask],bt[mask],be[mask]
    pp=pred(model,bx,th);full=score(pp,by)
    old=np.array([inc.get((tf,int(t)),0) for t in bt]);paired=(pp!=0)&(old!=0)
    n=int(paired.sum());ch=int(((pp==by)&paired).sum());base=int(((old==by)&paired).sum())
    gate=bool(choices and v[0]>=.6*v[1] and et[1]>=30 and et[0]>=.6*et[1] and et[1]>=.35*et[2] and n>=30 and ch>=.6*n and ch>base and wilson(ch,n)>.5 and full[1]>=.35*full[2])
    row=dict(tf=tf,horizon=h,measurement=measurement,features=x.shape[1],source_rows=len(x),threshold=th,validation=v,archive_holdout=et,biquote=full,paired=[ch,base,n],wilson=round(wilson(ch,n),3),screen=gate)
    res.append(row);print(json.dumps(row),flush=True)
json.dump(res,open('lower_structure_results.json','w'),indent=2)
