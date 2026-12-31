"""Fixed private M3 opening-context model on later actual BiQuote cohort.
Retrospective only: never a phone ledger, never backdates issued receipts."""
import json,sys,hashlib,joblib
from pathlib import Path
src=Path(sys.argv[1]) if len(sys.argv)>1 else Path('../m3open1231/m3_opening.py')
p=Path(sys.argv[2]) if len(sys.argv)>2 else Path('../m3open1231/shadow_M3_open.joblib')
sys.argv.insert(1,'unused-private-archive')
exec(src.read_text()[:src.read_text().index('ev=archive()[60]')])
assert hashlib.sha256(p.read_bytes()).hexdigest()=='f036cf3eaf5acb91b649b972e51426e6e0866cc012a8070651eeb29b460eaeb7'
model=joblib.load(p);x,y,t=m3_features(readnative('raw/1m.json'))
mask=t>=int(pd.Timestamp('2026-12-31T02:36:00Z').timestamp())
x,y,t=x[mask],y[mask],t[mask]
p=pred(model['model'],x,model['threshold']);a=score(p,y)
inc=incumbents('fresh_replay.log');old=np.array([inc.get(int(i),0) for i in t]);pair=(p!=0)&(old!=0);n=int(pair.sum())
ch=int(((p==y)&pair).sum());oldh=int(((old==y)&pair).sum());result=dict(total=a,paired=[ch,oldh,n],baseline=score(old,y),threshold=model['threshold'])
print(json.dumps(result));json.dump(result,open('fixed_m3_newer_results.json','w'),indent=2)
