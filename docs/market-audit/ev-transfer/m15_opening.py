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
# Separate M15 specialist at first opening print. Uses explicitly observed M15
# opening price, prior complete M5 only, no current high/low/close/volume.
# The body result is evaluated only after all 3 M5 bars are closed.
def micro_three(d):
    step=300
    c=d.c;prev=c.shift();tr=pd.concat([d.h-d.l,(d.h-prev).abs(),(d.l-prev).abs()],axis=1).max(axis=1)
    scale=tr.rolling(24,min_periods=24).median().replace(0,np.nan)
    body=(c-d.o)/scale;wick=((d[['o','c']].min(axis=1)-d.l)-(d.h-d[['o','c']].max(axis=1)))/scale
    loc=(2*c-d.h-d.l)/(d.h-d.l).replace(0,np.nan)
    r=(c-prev)/scale
    f={'ts':d.ts+step,'prev_close':c,'scale':scale}
    for k in [1,2,3,6,9,12,24]:
        f['b'+str(k)]=body.rolling(k).mean()
        f['w'+str(k)]=wick.rolling(k).mean()
        f['l'+str(k)]=loc.rolling(k).mean()
        f['r'+str(k)]=r.rolling(k).mean()
        f['v'+str(k)]=tr.rolling(k).mean()/scale
    for k in [1,2,3]:
        for name,a in [('body',body),('wick',wick),('loc',loc),('ret',r)]:
            f[f'{name}_lag{k}']=a.shift(k-1)
    f['contract']=tr.rolling(3).mean()/tr.rolling(12).mean()
    f['close_high']=(c-d.h.rolling(12).max())/scale
    f['close_low']=(c-d.l.rolling(12).min())/scale
    f['efficient']=c.diff(9).abs()/c.diff().abs().rolling(9).sum().replace(0,np.nan)
    f['complete']=d.ts.diff().eq(300).rolling(24).sum().eq(24)
    return pd.DataFrame(f)
def m15_features(data):
    m1=data
    m15=aggregate(m1,300,900)
    # The target's own first open is causal when first print is observed.
    f=micro_three(m1)
    x=pd.merge_asof(m15,f,left_on='ts',right_on='ts',direction='backward',tolerance=0)
    y=np.where(x.c-x.o>.10*(x.h-x.l),1,np.where(x.c-x.o<-.10*(x.h-x.l),-1,0))
    z=x.drop(columns=['ts','o','h','l','c','prev_close','scale','complete'])
    z['open_gap']=(x.o-x.prev_close)/x.scale
    z['hour_sin']=np.sin(2*np.pi*(x.ts%86400)/86400)
    z['hour_cos']=np.cos(2*np.pi*(x.ts%86400)/86400)
    ok=x['complete'].fillna(False).astype(bool)&z.notna().all(axis=1)
    return z[ok].clip(-12,12).to_numpy(np.float32),y[ok.to_numpy()],x.ts[ok].to_numpy(np.int64)
def readnative(path):
    q=json.load(open(path));assert q['symbol']=='XAUUSD' and q['interval']=='5m'
    return validate(pd.DataFrame([dict(ts=int(pd.Timestamp(b['openTime']).timestamp()),o=b['open'],h=b['high'],l=b['low'],c=b['close']) for b in q['bars'] if not b['isOpen']]),300)
def incumbents(log):
    r={}
    for l in open(log):
        if l.startswith('CASE M15 '):
            a=l.split();r[int(pd.Timestamp(a[2]).timestamp())]=int(a[4])
    return r
ev=archive()[300];x,y,t=m15_features(ev);c1=int(.70*len(y));c2=int(.85*len(y))
tr=np.where((np.arange(len(y))<c1)&(t+900<=t[c1]))[0];va=np.where((np.arange(len(y))>=c1)&(np.arange(len(y))<c2)&(t+900<=t[c2]))[0];te=np.arange(c2,len(y))
# Three-way classification: sideway uncertainty cannot be counted directional hit.
models={'ridge':make_pipeline(StandardScaler(),LogisticRegression(C=.12,max_iter=200)),
 'boost':HistGradientBoostingClassifier(max_iter=80,learning_rate=.045,max_leaf_nodes=12,min_samples_leaf=80,l2_regularization=18,early_stopping=False,random_state=31)}
options=[]
for name,m in models.items():
 m.fit(x[tr],y[tr])
 for th in [.40,.45,.50,.55,.60,.65]:
  v=score(pred(m,x[va],th),y[va]);ok=v[1]>=30 and v[1]>=.35*len(va)
  options.append((ok,wilson(v[0],v[1]),-th,name,th,v,m))
qual,_,_,name,th,v,m=max(options,key=lambda a:a[:5]);et=score(pred(m,x[te],th),y[te])
res={'frame':'M15','train':len(tr),'validation':v,'archive_holdout':et,'model':name,'threshold':th,'biquote':[]}
for tag,p,log,cut in [
  ('earlier','../transfer1231/raw/5m.json','../transfer1231/incumbent.log',EV_CUTOFF),
  ('newer','../latest1330/raw/5m.json','../latest1330/all_replay.log',int(pd.Timestamp('2026-12-31T00:40:00Z').timestamp())),
  ('most_recent','../latest1330/raw/5m.json','../latest1330/all_replay.log',int(pd.Timestamp('2026-12-31T04:36:00Z').timestamp()))]:
 bx,by,bt=m15_features(readnative(p));w=bt>=cut;bx,by,bt=bx[w],by[w],bt[w]
 s=pred(m,bx,th);a=score(s,by);prev=incumbents(log);old=np.array([prev.get(int(t),0) for t in bt]);pair=(s!=0)&(old!=0)
 n=int(pair.sum());ch=int(((s==by)&pair).sum());base=int(((old==by)&pair).sum())
 gate=bool(qual and v[0]>=.57*v[1] and et[1]>=30 and et[0]>=.57*et[1] and et[1]>=.35*et[2] and n>=30 and ch>=.57*n and ch>base and wilson(ch,n)>.5 and a[1]>=.35*a[2])
 res['biquote'].append(dict(tag=tag,all=a,paired=[ch,base,n],pass57=gate))
print(json.dumps(res,indent=2));json.dump(res,open('m15_opening_results.json','w'),indent=2)
# Save this exact research-only selected candidate for forward issuance.
# No model or raw source is committed. Frozen selection pre-dates future locks.
import joblib
joblib.dump(dict(model=m,threshold=th,frame='M15',policy='first observed M5 opening print, prior 24 complete M5 only'), 'shadow_M15_open.joblib')
