"""Independent horizon models using observed M5 opening and prior 24 completed M1 only.
Separate private EV BID training and native BiQuote MID evaluation. Research only.
"""
from pathlib import Path
# Share exact tested lower opening feature extractor and validated input routines.
# Local workspace retains the prior source; repository docs contains it beside this script.
helper=Path(__file__).with_name('m3_opening.py')
if not helper.exists():helper=Path(__file__).parent.parent/'m3open1231/m3_opening.py'
src=helper.read_text();exec(src[:src.index('def m3_features(')])

def m5_features(m1,m5,h):
 step=300
 micro=micro_three(m1);native=m5.copy();native['anchor']=native.c.shift(1)
 # Native previous close and entire target horizon aligned and contiguous. No outcome feature.
 ok=native.ts.diff().eq(step)
 for k in range(1,h):ok &= native.ts.diff().eq(step).shift(-k,fill_value=False)
 native['complete_target']=ok
 native['end_close']=native.c.shift(-(h-1));native['end_time']=native.ts+step*h
 # Target opening print separately observed in first M1; never use that bar's high/low/close.
 openings=m1[['ts','o']].rename(columns={'o':'opening_m1'})
 z=pd.merge(native[['ts','o','anchor','complete_target','end_close','end_time']],micro,on='ts',how='inner')
 z=pd.merge(z,openings,on='ts',how='inner')
 y=np.where(z.end_close-z.anchor>=.02,1,np.where(z.anchor-z.end_close>=.02,-1,0))
 X=z.drop(columns=['ts','o','anchor','end_close','end_time','complete_target','prev_close','scale','complete','opening_m1'])
 X['open_gap']=(z.opening_m1-z.prev_close)/z.scale
 X['hour_sin']=np.sin(2*np.pi*(z.ts%86400)/86400);X['hour_cos']=np.cos(2*np.pi*(z.ts%86400)/86400)
 good=z.complete&z.complete_target&z.end_close.notna()&z.anchor.notna()&(abs(z.prev_close-z.anchor)<1e-8)&(abs(z.o-z.opening_m1)<1e-8)&X.notna().all(axis=1)
 return X[good].clip(-12,12).to_numpy(np.float32),y[good.to_numpy()],z.ts[good].to_numpy(np.int64),z.end_time[good].to_numpy(np.int64)
def native_file(path,step,interval):
 q=json.load(open(path));assert q['symbol']=='XAUUSD' and q['interval']==interval
 return validate(pd.DataFrame([dict(ts=int(pd.Timestamp(b['openTime']).timestamp()),o=b['open'],h=b['high'],l=b['low'],c=b['close']) for b in q['bars'] if not b['isOpen']]),step)
def incs(path):
 out={}
 for l in open(path):
  if l.startswith('CASE M5 '):
   a=l.split();out[int(pd.Timestamp(a[2]).timestamp())]=int(a[4])
 return out
if __name__=='__main__':
 ev=archive()[60];ev5=aggregate(ev,60,300)
 bq=native_file('../latest1330/raw/1m.json',60,'1m');bq5=native_file('../latest1330/raw/5m.json',300,'5m');old=incs('../latest1330/all_replay.log');result=[]
 for h in [2,3,6]:
  X,y,t,e=m5_features(ev,ev5,h);keep=nonoverlap(t,e);X,y,t,e=X[keep],y[keep],t[keep],e[keep];c1=int(.70*len(y));c2=int(.85*len(y));tr=np.where((np.arange(len(y))<c1)&(e<=t[c1]))[0];va=np.where((np.arange(len(y))>=c1)&(np.arange(len(y))<c2)&(e<=t[c2]))[0];te=np.arange(c2,len(y))
  models={'ridge':make_pipeline(StandardScaler(),LogisticRegression(C=.12,max_iter=200)),'boost':HistGradientBoostingClassifier(max_iter=80,learning_rate=.045,max_leaf_nodes=12,min_samples_leaf=80,l2_regularization=18,early_stopping=False,random_state=31)}
  choices=[]
  for name,m in models.items():
   m.fit(X[tr],y[tr]);
   for th in [.4,.45,.5,.55,.6,.65]:
    v=score(pred(m,X[va],th),y[va]);ok=v[1]>=30 and v[1]>=.35*len(va);choices.append((ok,wilson(v[0],v[1]),-th,name,th,v,m))
  qual,_,_,name,th,v,m=max(choices,key=lambda a:a[:5]);test=score(pred(m,X[te],th),y[te]);bx,by,bt,be=m5_features(bq,bq5,h)
  row=dict(horizon_minutes=h*5,train=len(tr),validation=v,archive_holdout=test,model=name,threshold=th,bq=[])
  for tag,a,b in [('all',0,2**62),('newer',int(pd.Timestamp('2026-12-31T00:40:00Z').timestamp()),2**62),('recent',int(pd.Timestamp('2026-12-31T04:36:00Z').timestamp()),2**62)]:
   k=np.where((bt>=a)&(bt<b))[0];k=k[nonoverlap(bt[k],be[k])];p=pred(m,bx[k],th);actual=by[k];base=np.array([old.get(int(t),0) for t in bt[k]]);pair=(base!=0)&(p!=0);n=int(pair.sum());ch=int(((p==actual)&pair).sum());inc=int(((base==actual)&pair).sum());row['bq'].append(dict(tag=tag,all=score(p,actual),paired=[ch,inc,n],pass57=bool(qual and v[0]>=.57*v[1] and test[1]>=30 and test[0]>=.57*test[1] and n>=30 and ch>=.57*n and ch>inc and wilson(ch,n)>.5)))
  result.append(row)
  import joblib;joblib.dump(dict(model=m,threshold=th,frame='M5',horizon_minutes=h*5,policy='observed opening and 24 prior M1; prior native M5 close endpoint'),f'shadow_M5_open_{h*5}m.joblib')
 print(json.dumps(result,indent=2));json.dump(result,open('m5_opening_results.json','w'),indent=2)
