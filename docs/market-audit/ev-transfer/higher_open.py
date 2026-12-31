"""Research-only separate M30/H1/H4 opening models. Causal lower frame inputs, exact native target verification."""
from pathlib import Path
helper=Path(__file__).with_name('m15_opening.py')
if not helper.exists():helper=Path(__file__).parent.parent/'m15open1231/m15_opening.py'
src=helper.read_text();exec(src[:src.index('def m15_features(')].replace('def micro_three(d):\n    step=300','def micro_three(d,step):').replace("d.ts.diff().eq(300)","d.ts.diff().eq(step)"))
def readnative(path,step,interval):
 q=json.load(open(path));assert q['symbol']=='XAUUSD' and q['interval']==interval
 return validate(pd.DataFrame([dict(ts=int(pd.Timestamp(b['openTime']).timestamp()),o=b['open'],h=b['high'],l=b['low'],c=b['close']) for b in q['bars'] if not b['isOpen']]),step)
def opening(lower,native_target,base,target):
 # Same-source complete constituent aggregation; verify all four native target OHLC.
 agg=aggregate(lower,base,target); native=native_target.copy()
 target_rows=agg.merge(native,on=['ts','o','h','l','c'])
 # opening only is a feature; all other current values are solely label/eligibility.
 f=micro_three(lower,base); x=target_rows.merge(f,on='ts')
 y=np.where(x.c-x.o>.10*(x.h-x.l),1,np.where(x.c-x.o<-.10*(x.h-x.l),-1,0))
 z=x.drop(columns=['ts','o','h','l','c','prev_close','scale','complete'])
 z['open_gap']=(x.o-x.prev_close)/x.scale
 z['hour_sin']=np.sin(2*np.pi*(x.ts%86400)/86400);z['hour_cos']=np.cos(2*np.pi*(x.ts%86400)/86400)
 good=x.complete & z.notna().all(axis=1)
 return z[good].clip(-12,12).to_numpy(np.float32),y[good.to_numpy()],x.ts[good].to_numpy(np.int64)
def incumbents(log,tf):
 r={}
 for l in open(log):
  if l.startswith('CASE '+tf+' '):
   a=l.split();r[int(pd.Timestamp(a[2]).timestamp())]=int(a[4])
 return r
if __name__=='__main__':
 ev=archive(); result=[]
 for tf,base,target,bi,ti in [('M30',300,1800,'5m','30m'),('H1',900,3600,'15m','1h'),('H4',900,14400,'15m','4h')]:
  lower=ev[base]; target_ev=aggregate(lower,base,target)
  X,y,t=opening(lower,target_ev,base,target)
  if len(y)<100:
   result.append(dict(frame=tf,eligible=len(y),status='withheld_insufficient_complete_windows'));continue
  c1=int(.70*len(y));c2=int(.85*len(y));tr=np.where((np.arange(len(y))<c1)&(t+target<=t[c1]))[0];va=np.where((np.arange(len(y))>=c1)&(np.arange(len(y))<c2)&(t+target<=t[c2]))[0];te=np.arange(c2,len(y))
  models={'ridge':make_pipeline(StandardScaler(),LogisticRegression(C=.12,max_iter=200)),'boost':HistGradientBoostingClassifier(max_iter=80,learning_rate=.045,max_leaf_nodes=12,min_samples_leaf=80,l2_regularization=18,early_stopping=False,random_state=31)}
  options=[]
  for name,m in models.items():
   m.fit(X[tr],y[tr])
   for th in [.40,.45,.50,.55,.60,.65]:
    v=score(pred(m,X[va],th),y[va]);ok=v[1]>=30 and v[1]>=.35*len(va)
    options.append((ok,wilson(v[0],v[1]),-th,name,th,v,m))
  qual,_,_,name,th,v,m=max(options,key=lambda a:a[:5]);et=score(pred(m,X[te],th),y[te]);row=dict(frame=tf,train=len(tr),validation=v,archive_holdout=et,model=name,threshold=th,bq=[])
  for tag,cut in [('all',0),('newer',int(pd.Timestamp('2026-12-31T00:40:00Z').timestamp())),('recent',int(pd.Timestamp('2026-12-31T04:36:00Z').timestamp()))]:
   bx,by,bt=opening(readnative('../latest1400/raw/'+bi+'.json',base,bi),readnative('../latest1400/raw/'+ti+'.json',target,ti),base,target)
   k=bt>=cut;bx,by,bt=bx[k],by[k],bt[k];p=pred(m,bx,th);old=incumbents('../latest1400/all_replay.log',tf);o=np.array([old.get(int(i),0) for i in bt]);pair=(o!=0)&(p!=0);n=int(pair.sum());ch=int(((p==by)&pair).sum());inc=int(((o==by)&pair).sum())
   row['bq'].append(dict(tag=tag,all=score(p,by),paired=[ch,inc,n],pass57=bool(qual and v[0]>=.57*v[1] and et[1]>=30 and et[0]>=.57*et[1] and n>=30 and ch>=.57*n and ch>inc and wilson(ch,n)>.5)))
  result.append(row)
  import joblib;joblib.dump(dict(model=m,threshold=th,frame=tf,policy='lower-frame completed 24 and observed target opening; exact native body'),f'shadow_{tf}_open.joblib')
  print(json.dumps(row),flush=True)
 json.dump(result,open('higher_open_results.json','w'),indent=2)
