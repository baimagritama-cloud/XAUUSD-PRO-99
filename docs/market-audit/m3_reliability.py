"""Reliability diagnostics for actual frozen M3 host locks; no threshold tuning."""
import json,sys,math,datetime
from pathlib import Path
DIGEST='f036cf3eaf5acb91b649b972e51426e6e0866cc012a8070651eeb29b460eaeb7'
def wilson(k,n):
 if not n:return None
 z=1.96;p=k/n;center=(p+z*z/(2*n))/(1+z*z/n);w=z*math.sqrt(p*(1-p)/n+z*z/(4*n*n))/(1+z*z/n)
 return [max(0,center-w),min(1,center+w)]
def read(root):
 issued={};settled={}
 for p in [root/'m3open1231/shadow_m3_0303.json',*sorted((root/'freshlock').glob('*/m3_shadow.json'))]:
  try:d=json.loads(p.read_text());a=int(d['origin']);issued_ms=int(datetime.datetime.fromisoformat(d['issued']).timestamp()*1000)
  except (ValueError,OSError,KeyError):continue
  if d['model_sha256']!=DIGEST or d['scope']!='M3_next_body_opening_research_only' or not 0<=issued_ms-a*1000<30000 or not 0<=issued_ms-d['quote_src']<=15000:continue
  assert a not in issued or issued[a]==d
  issued[a]=d
 for p in sorted((root/'m3open1231').glob('settled_m3_*.json')):
  try:d=json.loads(p.read_text());a=int(d['origin'])
  except (ValueError,OSError,KeyError):continue
  assert a not in settled
  if a not in issued:continue
  v=issued[a]
  assert d['end']==v['end'] and abs(d['open']-v['opening_print'])<1e-8 and d['challenger']==v['challenger'] and d['incumbent']==v['incumbent'] and d['received']>=d['end']*1000
  settled[a]=d
 out=[]
 for a in sorted(settled):
  v=issued[a];d=settled[a];p={int(k):float(x) for k,x in v['conditional_prob'].items()}
  assert set(p)=={-1,0,1} and abs(sum(p.values())-1)<1e-6 and all(0<=x<=1 for x in p.values())
  if not v['challenger']:continue
  assert p[v['challenger']]>=v['threshold'] and p[v['challenger']]==max(p.values())
  out.append((p,v['challenger'],d['actual']))
 return out
def metric(rows):
 n=len(rows);k=sum(d==a for p,d,a in rows)
 return dict(n=n,correct=k,empirical_rate=k/n if n else None,average_model_score=sum(p[d] for p,d,a in rows)/n if n else None,wilson95=wilson(k,n),brier_multiclass=sum(sum((p[c]-(a==c))**2 for c in [-1,0,1]) for p,d,a in rows)/n if n else None)
def report(rows):
 return dict(all=metric(rows),bins={f'{lo:.2f}-{hi:.2f}':metric([r for r in rows if lo<=r[0][r[1]]<hi]) for lo,hi in [(.4,.45),(.45,.5),(.5,.6),(.6,1.01)]})
if __name__=='__main__':print(json.dumps(report(read(Path(sys.argv[1]))),indent=2))
