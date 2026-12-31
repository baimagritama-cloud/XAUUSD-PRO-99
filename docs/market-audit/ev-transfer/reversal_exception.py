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
# Targeted reversal exception. Not a general direction model, never inverts
# an incumbent forecast absent an independently supported historical setup.
# Fixed candidate rules, validation selects rule, final source holdout untouched
# by selection. Actual BQ replay shares historically explored data, not final
# prospective evidence. Neutral is a miss, uncertain events abstain.
def cases(df,tf,h):
    step=SPECS[tf][0];c=df.c;prev=c.shift();tr=pd.concat([df.h-df.l,(df.h-prev).abs(),(df.l-prev).abs()],axis=1).max(axis=1)
    w={'H8':6,'H12':4}.get(tf,12)
    scale=tr.shift().rolling(w,min_periods=w).median().replace(0,np.nan)
    rangez=(df.h-df.l)/scale
    ret=(c-prev)/scale;mom=(c-c.shift(3))/scale
    wicklow=(df[['o','c']].min(axis=1)-df.l)/scale
    wickhigh=(df.h-df[['o','c']].max(axis=1))/scale
    loc=(c-df.l)/(df.h-df.l).replace(0,np.nan)
    low=df.l.shift().rolling(w).min();high=df.h.shift().rolling(w).max()
    fast=(c-c.ewm(span=5,adjust=False).mean())/scale
    # Direction of pre-existing impulse, frozen at forecast origin.
    impulse=np.where(mom>=1,1,np.where(mom<=-1,-1,0))
    bullish=(impulse==-1);bearish=(impulse==1)
    masks=[]
    for name,up,down in [
      ('extreme_wick',bullish&(rangez>=1.5)&(wicklow>=.35)&(loc>=.25),bearish&(rangez>=1.5)&(wickhigh>=.35)&(loc<=.75)),
      ('failed_breakout',bullish&(df.l<low)&(c>low+scale*.1),bearish&(df.h>high)&(c<high-scale*.1)),
      ('exhaustion',bullish&(ret<=-1.5)&(rangez>=1.8)&(fast<=-1),bearish&(ret>=1.5)&(rangez>=1.8)&(fast>=1)),
      ('rejection_close',bullish&(wicklow>=.5)&(loc>=.60),bearish&(wickhigh>=.5)&(loc<=.40)),
      ('compression_turn',bullish&(rangez<=.9)&(c>df.o)&(loc>=.65),bearish&(rangez<=.9)&(c<df.o)&(loc<=.35)),
      ('engulfing_recovery',bullish&(df.o<=prev)&(c>df.o.shift())&(c>df.o),bearish&(df.o>=prev)&(c<df.o.shift())&(c<df.o)),
      ('overextension_recover',bullish&(fast<=-.8)&(wicklow>=.25)&(loc>=.40),bearish&(fast>=.8)&(wickhigh>=.25)&(loc<=.60)),
      ('swing_retest',bullish&(df.l<=low+.15*scale)&(loc>=.55),bearish&(df.h>=high-.15*scale)&(loc<=.45))
    ]: masks.append((name,np.where(up,1,np.where(down,-1,0))))
    future=c.shift(-h)
    if tf in ['M2','M3','M15'] and h==1:delta=future-df.o.shift(-1);thr=.10*(df.h.shift(-1)-df.l.shift(-1))
    elif tf=='M1':delta=future-df.o.shift(-1);thr=.02
    else:delta=future-c;thr=.02
    y=np.where(delta>thr,1,np.where(delta<-thr,-1,0));gap=df.ts.diff()
    stepgap=(gap==step) if tf!='D1' else ((gap>=step)&(gap<=4*step))
    # H8/H12 historical prefix may include observed discontinuity; never across outcome.
    prefixgap=((gap>=step)&(gap<=3*step)) if tf in ['H8','H12'] else stepgap
    good=prefixgap.rolling(w,min_periods=w).sum().eq(w)&scale.notna()&future.notna()
    for k in range(1,h+1):good &= stepgap.shift(-k,fill_value=False)
    t=df.ts.shift(-1)[good].to_numpy(np.int64);end=(df.ts.shift(-h)[good]+step).to_numpy(np.int64)
    y=y[good.to_numpy()];p=np.column_stack([m[1] for m in masks])[good.to_numpy()]
    ix=nonoverlap(t,end);return p[ix],y[ix],t[ix],end[ix],[m[0] for m in masks]
ev=archive();bq=native();e={}
for t,(step,_) in SPECS.items():
 if step in ev:e[t]=ev[step]
 else:
  base={'M2':60,'M3':60,'M30':900,'H8':14400,'H12':14400}[t];e[t]=aggregate(ev[base],base,step)
inc={}
for l in open('incumbent.log'):
 if l.startswith('CASE '):
  x=l.split();inc[x[1],int(pd.Timestamp(x[2]).timestamp())]=int(x[4])
results=[]
for tf in SPECS:
 for h in ([2,3,6] if tf=='M5' else [1]):
  p,y,t,end,names=cases(e[tf],tf,h)
  if len(y)<90:continue
  c1=int(.70*len(y));c2=int(.85*len(y))
  tr=(np.arange(len(y))<c1)&(end<t[c1]);va=(np.arange(len(y))>=c1)&(np.arange(len(y))<c2)&(end<t[c2]);te=np.arange(len(y))>=c2
  options=[]
  for i,name in enumerate(names):
   a=score(p[tr,i],y[tr]);v=score(p[va,i],y[va])
   # targeted exception may be rare; minimum 30 train and 30 validation
   # and lower bound >.5 both. Evaluate total incumbent coverage separately.
   ok=a[1]>=30 and v[1]>=30 and a[0]>=.6*a[1] and v[0]>=.6*v[1] and wilson(a[0],a[1])>.5 and wilson(v[0],v[1])>.5
   options.append((ok,wilson(v[0],v[1]),wilson(a[0],a[1]),i,a,v))
  chosen=max(options);qualified,_,_,i,a,v=chosen
  et=score(p[te,i],y[te]);cont=score(-p[te,i],y[te])
  bp,by,bt,be,_=cases(bq[tf],tf,h);mask=bt>=EV_CUTOFF;bp,by,bt=bp[mask],by[mask],bt[mask]
  old=np.array([inc.get((tf,int(t)),0) for t in bt])
  # An exception only where the actual incumbent disagrees with trigger.
  change=(bp[:,i]!=0)&(old==-bp[:,i]);new=np.where(change,bp[:,i],old)
  n=int(change.sum());ch=int(((new==by)&change).sum());bh=int(((old==by)&change).sum())
  total=score(new,by);base=score(old,by)
  gate=bool(qualified and et[1]>=30 and et[0]>=.6*et[1] and wilson(et[0],et[1])>.5 and et[0]>cont[0] and n>=30 and ch>=.6*n and ch>bh and wilson(ch,n)>.5 and total[0]>base[0] and total[1]==base[1])
  row=dict(tf=tf,h=h,rule=names[i],train=a,validation=v,holdout=et,holdout_continuation=cont,biquote_exception=[ch,bh,n],biquote_patched=total,biquote_incumbent=base,screen=gate)
  results.append(row);print(json.dumps(row),flush=True)
json.dump(results,open('reversal_exception_results.json','w'),indent=2)
