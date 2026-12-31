"""Receipt-preserving source timestamp diagnostic; not a path predictor or first-touch scorer."""
import collections,json,sys
from pathlib import Path
def audit(lines,start=None,end=None):
 groups=collections.defaultdict(list);last=None;regress=0;bad=0;receipt_regress=0;last_receipt=None
 for line in lines:
  try:
   t,r,p=line.strip().split('\t');t=int(t);r=int(r);p=float(p)
   if not 0<p<float('inf') or r<t or r-t>15000:raise ValueError()
  except (ValueError,TypeError):
   bad+=1;continue
  if start is not None and t<start or end is not None and t>=end:continue
  if last is not None and t<last:regress+=1
  if last_receipt is not None and r<last_receipt:receipt_regress+=1
  last=t;last_receipt=r;groups[t].append((r,p))
 keys=sorted(groups);gaps=[b-a for a,b in zip(keys,keys[1:])];conflicts=[t for t,v in groups.items() if len({p for _,p in v})>1]
 return dict(valid_received=sum(map(len,groups.values())),distinct_source_times=len(groups),distinct_prices_same_source=len(conflicts),same_price_duplicate_groups=sum(len(v)>1 and len({p for _,p in v})==1 for v in groups.values()),invalid_rows=bad,source_regressions=regress,receipt_regressions=receipt_regress,source_gap_over_10s=sum(x>10000 for x in gaps),max_source_gap_ms=max(gaps,default=None),max_delivery_age_ms=max((r-t for t,v in groups.items() for r,p in v),default=None),first_source=keys[0] if keys else None,last_source=keys[-1] if keys else None)
if __name__=='__main__':
 print(json.dumps(audit(Path(sys.argv[1]).read_text().splitlines(),*(int(v) for v in sys.argv[2:])),indent=2))
