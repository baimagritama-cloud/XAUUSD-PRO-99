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
# Research: explicit error-adaptive regime specialists (not another global classifier).
# Outcomes must settle strictly before they update scores. In each domain, priors
# are normalized direction statistics, not merged raw prices.
def weekly_proxy(d):
    b=d.copy(); dt=pd.to_datetime(b.ts,unit='s',utc=True);b['day']=dt.dt.dayofweek
    b=b[b.day<5].copy();b['week']=b.ts-b.day*86400
    g=b.groupby('week').agg(ts=('ts','min'),last=('ts','max'),days=('day','nunique'),count=('ts','size'),o=('o','first'),h=('h','max'),l=('l','min'),c=('c','last')).reset_index()
    # Strict UTC Mon–Fri observed weeks only. Never an assertion of broker W1 session.
    a=g[(g.ts==g.week)&(g['last']==g.week+4*86400)&(g.days==5)&(g['count']==5)]
    return a[['ts']+PCOLS].reset_index(drop=True)
def sign(a,dead=0):return np.where(a>dead,1,np.where(a<-dead,-1,0))
NAMES=['momentum','ema_trend','rejection','range_reversal','squeeze_breakout','structure','trend_pullback','pressure','market_context','counter_context']
def dataset(data,tf,h):
    df=data[tf].copy();step=SPECS[tf][0];w={'H1':18,'H8':8,'H12':6,'W1':8}.get(tf,14)
    c=df.c;prev=c.shift()
    tr=pd.concat([df.h-df.l,(df.h-prev).abs(),(df.l-prev).abs()],axis=1).max(axis=1)
    atr=tr.rolling(w,min_periods=w).median().replace(0,np.nan)
    ret=c.diff();eff=c.diff(w).abs()/ret.abs().rolling(w).sum().replace(0,np.nan)
    squeeze=tr.rolling(4).mean()/atr
    vol=tr.rolling(6).mean()/atr
    ema=(c.ewm(span=5,adjust=False).mean()-c.ewm(span=13,adjust=False).mean())/atr
    body=(c-df.o)/atr
    wick=((df[['o','c']].min(axis=1)-df.l)-(df.h-df[['o','c']].max(axis=1)))/atr
    hi=df.h.shift().rolling(8).max();lo=df.l.shift().rolling(8).min()
    loc=(2*c-hi-lo)/(hi-lo).replace(0,np.nan)
    pressure=(body+wick*.5).rolling(3).mean()
    r3=c.diff(3)/atr;r8=c.diff(8)/atr
    regime=np.select([squeeze<.70,vol>1.60,eff>.42],[0,1,2],default=3).astype(int)
    # Context uses only actually closed higher candles.
    contexts={'M1':'M5','M2':'M5','M3':'M15','M5':'M15','M15':'H1','M30':'H1','H1':'H4','H4':'D1','H8':'D1','H12':'D1'}
    cx=np.zeros(len(df))
    if tf in contexts:
        key=contexts[tf];a=data[key];cs=a.c;scale=(a.h-a.l).rolling(12,min_periods=12).median().replace(0,np.nan)
        b=pd.DataFrame({'closed':a.ts+SPECS[key][0],'v':(cs.ewm(span=5,adjust=False).mean()-cs.ewm(span=13,adjust=False).mean())/scale})
        cx=pd.merge_asof(pd.DataFrame({'origin':df.ts+step}),b,left_on='origin',right_on='closed',direction='backward',tolerance=SPECS[key][0]*2).v.fillna(0).to_numpy()
    regime=regime*3+(sign(cx,.12)+1)
    rules=np.column_stack([
      sign(r3,.15),sign(ema,.12),sign(wick,.18),-sign(loc,.60),
      np.where((squeeze<1.05)&(np.abs(loc)>.65),sign(loc,.65),0),
      sign(r8,.35),np.where((sign(ema,.12)!=sign(body,.12))&(eff>.28),sign(ema,.12),0),
      sign(pressure,.12),sign(cx,.12),-sign(cx,.12)])
    # M1 historical opening proxy; M2/M3/M15 use body; M5 uses endpoint.
    future=c.shift(-h);nopen=df.o.shift(-1)
    if tf in ['M2','M3','M15'] and h==1: delta=future-nopen;thr=.10*(df.h.shift(-1)-df.l.shift(-1));measurement='body'
    elif tf=='M1':delta=future-nopen;thr=.02;measurement='open_proxy_endpoint'
    else:delta=future-c;thr=.02;measurement='prior_close_endpoint'
    if tf=='W1': measurement='UTC_full_week_proxy_endpoint'
    y=np.where(delta>thr,1,np.where(delta<-thr,-1,0))
    gap=df.ts.diff()
    okgap=(gap==step) if tf not in ['D1','H8','H12','W1'] else ((gap>=step)&(gap<=step*(4 if tf in ['D1','W1'] else 3)))
    ok=okgap.rolling(w,min_periods=w).sum().eq(w)
    # W1 consecutive observed full weeks only for outcome; warmup tolerates one
    # omitted holiday week without inventing missing observations.
    for k in range(1,h+1):ok &= (gap.shift(-k)==step if tf in ['H8','H12','W1'] else okgap.shift(-k,fill_value=False))
    good=(ok & atr.notna() & eff.notna() & future.notna() & hi.notna()).to_numpy()
    t=df.ts.shift(-1).fillna(0).astype('int64').to_numpy()[good]
    end=(df.ts.shift(-h).fillna(0).astype('int64').to_numpy()+step)[good]
    z=nonoverlap(t,end)
    return rules[good][z],regime[good][z],y[good][z],t[z],end[z],measurement

def stats(r,g,y):
    hit=np.zeros((12,len(NAMES)));count=hit.copy()
    for k in range(12):
        R=r[g==k];Y=y[g==k]
        if len(Y):
            count[k]=(R!=0).sum(axis=0);hit[k]=((R==Y[:,None])&(R!=0)).sum(axis=0)
    return hit,count

def run(prior,r,g,y,t,end,half,threshold,adaptive=True):
    ph,pc=prior
    # Shrink each regime to the frame-wide observed success. Fixed prior
    # strength rather than enormous sample domination after source change.
    global_p=(ph.sum(axis=0)+4)/(pc.sum(axis=0)+8)
    prob=(ph+50*global_p[None,:])/(pc+50)
    prior_n=np.minimum(pc+12,40.)
    h=prob*prior_n;n=prior_n.copy()
    out=np.zeros(len(y),dtype=int);choice=np.full(len(y),-1,int);confidence=np.zeros(len(y))
    decay=2**(-1/half) if adaptive else 1
    j=0
    for i in range(len(y)):
        while j<i and end[j]<=t[i]:
            if adaptive:
                k=g[j];active=r[j]!=0
                h[k]*=decay;n[k]*=decay
                h[k]+=((r[j]==y[j])&active);n[k]+=active
            j+=1
        k=g[i];eligible=(r[i]!=0)
        # posterior plus conservative penalty, no arbitrary 60% output.
        p=(h[k]+2)/(n[k]+4)
        value=np.where(eligible,p-0.5*np.sqrt(p*(1-p)/(n[k]+4)),-1)
        ix=int(np.argmax(value))
        if value[ix]>=threshold:out[i]=r[i,ix];choice[i]=ix;confidence[i]=value[ix]
    return out,choice,confidence

def took(d,c,y,g):
    names={}
    for i,name in enumerate(NAMES):
        m=c==i;names[name]=[int(((d==y)&m).sum()),int(m.sum())]
    reg={}
    for i in range(12):
        m=(g==i)&(d!=0);reg[str(i)]=[int(((d==y)&m).sum()),int(m.sum())]
    return names,reg

ev=archive();bq=native();e={}
for t,(step,_) in SPECS.items():
    if step in ev:e[t]=ev[step]
    else:
        base={'M2':60,'M3':60,'M30':900,'H8':14400,'H12':14400}[t]
        e[t]=aggregate(ev[base],base,step)
e['W1']=weekly_proxy(e['D1']);bq['W1']=weekly_proxy(bq['D1']);SPECS['W1']=(604800,[3,6,12,14])
inc={}
for l in open('incumbent.log'):
    if l.startswith('CASE '):
        x=l.split();inc[x[1],int(pd.Timestamp(x[2]).timestamp())]=int(x[4])
res=[]
for tf in SPECS:
  if len(sys.argv)>2 and tf not in sys.argv[2:]:continue
  for h in ([2,3,6] if tf=='M5' else [1]):
    r,g,y,t,end,measurement=dataset(e,tf,h)
    if len(y)<50:
        print('UNTESTABLE',tf,h,len(y),flush=True);continue
    c1=int(len(y)*.70);c2=int(len(y)*.85)
    train=np.where((np.arange(len(y))<c1)&(end<t[c1]))[0]
    valid=np.where((np.arange(len(y))>=c1)&(np.arange(len(y))<c2)&(end<t[c2]))[0]
    test=np.arange(c2,len(y)); prior=stats(r[train],g[train],y[train])
    # All choice is on the earlier validation window, not final test.
    choices=[]
    for hl in (32,128,512):
      for adapt in (False,True):
        # Run once at threshold 0.47, sweep confidence cutoff after outcome logic
        p,ci,conf=run(prior,r[valid],g[valid],y[valid],t[valid],end[valid],hl,0.0,adapt)
        for threshold in (.47,.50,.53,.56,.59):
            # Recompute the conservative value threshold directly for accuracy.
            # For deterministic decisions the winner is independent of threshold.
            # run has small windows for slow frames.
            pp=np.where(conf>=threshold,p,0)
            s=score(pp,y[valid]);cov=s[1]/max(1,len(valid))
            if s[1]>=30 and cov>=.35:choices.append((wilson(s[0],s[1]),cov,-threshold,hl,adapt,threshold,s))
    chosen=max(choices) if choices else (0,0,-.47,128,True,.47,(0,0,len(valid)))
    _,_,_,hl,adapt,threshold,vs=chosen
    # Refit prior on only outcomes settled before archive test starts.
    pre=np.where((np.arange(len(y))<c2)&(end<t[c2]))[0]
    prior2=stats(r[pre],g[pre],y[pre])
    p,ci,conf=run(prior2,r[test],g[test],y[test],t[test],end[test],hl,threshold,adapt)
    et=score(p,y[test]);rules_test,regime_test=took(p,ci,y[test],g[test])
    br,bg,by,bt,be,_=dataset(bq,tf,h)
    mask=bt>=EV_CUTOFF;br,bg,by,bt,be=br[mask],bg[mask],by[mask],bt[mask],be[mask]
    bp,bci,bconf=run(prior2,br,bg,by,bt,be,hl,threshold,adapt)
    full=score(bp,by);old=np.array([inc.get((tf,int(i)),0) for i in bt]);paired=(bp!=0)&(old!=0)
    pn=int(paired.sum());ph=int(((bp==by)&paired).sum());bh=int(((old==by)&paired).sum())
    gate=bool(choices and vs[0]>=.6*vs[1] and et[1]>=30 and et[0]>=.6*et[1] and et[1]>=.35*et[2] and pn>=30 and ph>=.6*pn and ph>bh and wilson(ph,pn)>.5 and full[1]>=.35*full[2])
    row=dict(tf=tf,h=h,measurement=measurement,archive_rows=len(e[tf]),hl=hl,adaptive=adapt,threshold=threshold,valid=vs,archive_test=et,biquote=full,paired=[ph,bh,pn],wilson=round(wilson(ph,pn),3),screen=gate,rules=rules_test,regimes=regime_test)
    res.append(row);print(json.dumps(row),flush=True)
json.dump(res,open('adaptive_specialists_slow_results.json' if len(sys.argv)>2 else 'adaptive_specialists_results.json','w'),indent=2)
