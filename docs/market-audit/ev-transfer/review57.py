"""Rescreen frozen past research metrics against an interim 57% point target.
No refit, selection, new outcome, or production gate edit. Repeat/exploratory
cohorts remain research evidence only. Data inputs aggregate metrics, not raw data.
"""
import json,math
from pathlib import Path
root=Path(__file__).resolve().parent.parent
T=.57
def wilson(h,n):
 if not n:return 0.
 p=h/n;z=1.96
 return (p+z*z/(2*n)-z*math.sqrt(p*(1-p)/n+z*z/(4*n*n)))/(1+z*z/n)
def qual(h,n,e=None):
 return n>=30 and h>=T*n and wilson(h,n)>.5 and (e is None or n>=.35*e)
def read(p):return json.load(open(root/p))
families=[
 ('EV three-class','transfer1231/results_three_class.json','archive_selection','archive_holdout','biquote'),
 ('EV binary','transfer1231/results_binary.json','archive_selection','archive_holdout','biquote'),
 ('TF context','transfer1231/context_results.json','selection','archive_holdout','biquote'),
 ('Adaptive specialists','adaptive1231/adaptive_specialists_combined.json','valid','archive_test','biquote'),
 ('Lower microstructure','lower1231/lower_structure_results.json','validation','archive_holdout','biquote'),
 ('Source residual','residual1231/target_residual_results.json','valid','archive_adaptive','biquote_adaptive')]
report=[]
for name,path,v,e,b in families:
 rows=read(path)
 outcomes=[]
 for x in rows:
  vh,vn,ve=x[v];eh,en,ee=x[e];bh,bn,be=x[b];ch,old,pn=x['paired']
  ok=qual(vh,vn,ve) and qual(eh,en,ee) and qual(bh,bn,be) and qual(ch,pn) and ch>old
  outcomes.append(dict(scope=f"{x['tf']}:{x.get('horizon',x.get('h',1))}",validation=qual(vh,vn,ve),ev=qual(eh,en,ee),bq=qual(bh,bn,be),paired=qual(ch,pn) and ch>old,pass57=ok))
 report.append((name,outcomes))
outcomes=[]
for x in read('reversal1231/reversal_exception_results.json'):
 ta,tn,_=x['train'];va,vn,_=x['validation'];ha,hn,_=x['holdout'];ch,bh,pn=x['biquote_exception'];ph,nn,e=x['biquote_patched'];oh,on,_=x['biquote_incumbent']
 ok=qual(ta,tn) and qual(va,vn) and qual(ha,hn) and ha>x['holdout_continuation'][0] and qual(ch,pn) and ch>bh and ph>oh and nn==on
 outcomes.append(dict(scope=f"{x['tf']}:{x['h']}",training=qual(ta,tn),validation=qual(va,vn),ev=qual(ha,hn),paired=qual(ch,pn) and ch>bh,equals_coverage=nn==on,pass57=ok))
report.append(('Reversal exception',outcomes))
outcomes=[]
for x in read('hourly1231/hourly_results.json')['results']:
 if 'archive_holdout' not in x:continue
 v,e,b=x['validation'],x['archive_holdout'],x['biquote_holdout']
 def hour(s):return qual(s['hits'],s['issued'],s['eligible']) and s['hits']>max(s['persistence'],s['clock_majority'])
 outcomes.append(dict(scope=f"lead:{x['lead']}",validation=hour(v),ev=hour(e),bq=hour(b),pass57=hour(v) and hour(e) and hour(b)))
report.append(('D1 hourly',outcomes))
for name,path in [('Strict/wide paths','path_research/path_research_results.json'),('Entry strip paths','strip1231/path_research_results.json')]:
 outcomes=[]
 for k,x in read(path).items():
  if 'archive_holdout' not in x:
   outcomes.append(dict(scope=k,pass57=False,insufficient_eligible=True));continue
  def path_qual(s):
   h,old,n=s['paired']
   return qual(h,n) and h>old and qual(s['hit_issued'],s['known_issued']) and s['issued']>=.35*s['rows']
  v,e,b=x['validation'],x['archive_holdout'],x['biquote_holdout']
  outcomes.append(dict(scope=k,validation=path_qual(v),ev=path_qual(e),bq=path_qual(b),pass57=path_qual(v) and path_qual(e) and path_qual(b)))
 report.append((name,outcomes))
for n,r in report: print(n,len(r),sum(x['pass57'] for x in r),[x['scope'] for x in r if x['pass57']])
json.dump(report,open(root/'gate57/review57_results.json','w'),indent=2)
