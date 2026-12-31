"""Research-only dedicated M1/M2/M3 predictors; fixed feature sets, regularized
training by timeframe, chronological held-out evaluation. No live/production
claims or model promotion. Source captured actual closed native BiQuote M1."""
import json,math,statistics,datetime
from pathlib import Path

SPEC={
 # distinct closed-window features and regularization fixed before evaluation
 'M1':(1,12,3,8,.25),
 'M2':(2,12,2,6,.30),
 'M3':(3,18,3,9,.35),
}
MIN_PROB=.55
def sign(x,t=0):return 1 if x>t else -1 if x<-t else 0
def aggregate(native,m):
 step=60000; result=[]
 for start in sorted(native):
  if start%(m*step) or any(start+j*step not in native for j in range(m)):continue
  b=[native[start+j*step] for j in range(m)]
  result.append((start,b[0][0],max(x[1] for x in b),min(x[2] for x in b),b[-1][3]))
 return result
def feature(b,j,tf):
 m,w,short,long,ridge=SPEC[tf]
 if j<w or any(b[k][0]-b[k-1][0]!=m*60000 for k in range(j-w+1,j+1)):return None
 q=b[j-w:j+1];c=q[-1];o,h,l,x=c[1:];scale=statistics.median(z[2]-z[3] for z in q[:-1])
 if scale<=.02:return None
 body=(x-o)/scale; wick=((min(o,x)-l)-(h-max(o,x)))/scale
 ret=lambda k:(x-b[j-k][4])/scale
 mean=lambda k:sum(z[4] for z in b[j-k+1:j+1])/k
 range_pos=(2*x-h-l)/max(h-l,.02)
 if tf=='M1':
  return [body,wick,ret(1),ret(short),ret(long),range_pos,(h-l)/scale]
 if tf=='M2':
  return [ret(1),ret(short),ret(long), (x-mean(6))/scale,body,range_pos,wick]
 # M3 specializes in closed structure and sustained trend rather than M1 wick reversal
 hi=max(z[2] for z in q[:-1]);lo=min(z[3] for z in q[:-1])
 return [ret(short),ret(long),(mean(3)-mean(9))/scale,body,(x-hi)/scale,(x-lo)/scale,range_pos]
def training_rows(b,tf):
 m,*_=SPEC[tf];step=m*60000
 out=[]
 for j in range(len(b)-1):
  f=feature(b,j,tf)
  if f is None or b[j+1][0]-b[j][0]!=step:continue
  a=b[j+1];d=sign(a[4]-a[1],.02 if tf=='M1' else .1*(a[2]-a[3]))
  out.append((a[0],f,d))
 return out
def logistic(z):
 return 1/(1+math.exp(-max(-35,min(35,z))))
def fit(rows,tf):
 train=[r for r in rows if r[2]!=0]
 if len(train)<20:return None
 dim=len(train[0][1]);mean=[statistics.mean(r[1][i] for r in train) for i in range(dim)]
 sd=[max(.1,statistics.pstdev(r[1][i] for r in train)) for i in range(dim)]
 xx=[[1]+[max(-5,min(5,(f[i]-mean[i])/sd[i])) for i in range(dim)] for _,f,_ in train];yy=[int(r[2]>0) for r in train]
 w=[0.]*(dim+1);reg=SPEC[tf][-1]
 for _ in range(300):
  g=[0.]*(dim+1)
  for x,y in zip(xx,yy):
   err=logistic(sum(a*b for a,b in zip(w,x)))-y
   for i,v in enumerate(x):g[i]+=err*v/len(train)
  for i in range(dim+1):w[i]-=.15*(g[i]+(reg*w[i] if i else 0))
 return dict(mean=mean,sd=sd,weights=w)
def predict(model,f):
 if model is None or f is None:return 0,None
 x=[1]+[max(-5,min(5,(v-m)/s)) for v,m,s in zip(f,model['mean'],model['sd'])]
 p=logistic(sum(a*b for a,b in zip(model['weights'],x)))
 return (1 if p>=MIN_PROB else -1 if p<=1-MIN_PROB else 0),p
def wilson(h,n):
 if not n:return 0
 p=h/n;z=1.96
 return (p+z*z/(2*n)-z*math.sqrt(p*(1-p)/n+z*z/(4*n*n)))/(1+z*z/n)
def read_native(path):
 b={}
 for l in Path(path).read_text().splitlines():
  t,ts,o,h,lo,c,*_=l.split()
  if t=='M1':b[int(ts)]=(float(o),float(h),float(lo),float(c))
 return b
def read_incumbent(path):
 inc={}
 for l in Path(path).read_text().splitlines():
  if l.startswith('CASE '):
   x=l.split();t=x[1]
   if t in SPEC:
    ts=int(datetime.datetime.fromisoformat(x[2]).timestamp()*1000)
    inc[t,ts]=int(x[4])
 return inc
if __name__=='__main__':
 native=read_native('bars.tsv');inc=read_incumbent('replay.log')
 models={}
 for tf,(m,*_) in SPEC.items():
  rows=training_rows(aggregate(native,m),tf)
  split=int(.6*len(rows));test=rows[split:]
  # Embargo one target close at the split; its actual receipt at issue is not known.
  train=[r for r in rows[:split] if r[0]+m*60000<test[0][0]]
  model=fit(train,tf);models[tf]=dict(model=model,last_train_outcome=train[-1][0]+m*60000,feature_spec=SPEC[tf]) if model else None
  q=d=hit=pair=alt=base=0
  for t,f,a in test:
   p,_=predict(model,f);q+=1
   if not p:continue
   d+=1;hit+=p==a
   old=inc.get((tf,t))
   if old in (-1,1):
    pair+=1;alt+=p==a;base+=old==a
  print(tf,'train',len(train),'test',q,'dir',d,'hits',hit,'paired',pair,'challenger',alt,'incumbent',base,'lower',round(wilson(alt,pair),3),'PASS',pair>=30 and alt/pair>=.60 and alt>base and wilson(alt,pair)>.5)
 Path('dedicated_shadow_models.json').write_text(json.dumps(models,indent=2))
