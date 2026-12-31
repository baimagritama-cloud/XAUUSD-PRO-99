"""Aggregate only saved, receipt-verified outcomes; deduplicate origins and preserve nonoverlap."""
import json,sys,glob,datetime
from collections import defaultdict
from pathlib import Path

def add(rows,key,v,fields):
 if key not in rows:rows[key]=dict(v);return
 old=rows[key]
 if old.get('status')=='conflict':return
 old_set='actual' in old; new_set='actual' in v
 # An inconsistent immutable issuance or independently resolved result is withheld, never selected by hit.
 if any(old.get(k)!=v.get(k) for k in fields) or (old_set and new_set and any(old.get(k)!=v.get(k) for k in ('actual','challenger_correct','incumbent_correct','correct','actual_close','ohlc'))):
  rows[key]=dict(status='conflict',origin=v.get('origin',v.get('start')),end=v.get('end'));return
 if new_set and not old_set:rows[key]=dict(v)

def score(rows,challenger=True):
 counts=dict(settled_directional=0,correct=0,paired=0,challenger_paired_correct=0,incumbent_paired_correct=0,abstained=0,pending=0,overlap_excluded=0,conflict=0)
 last=-1
 for v in sorted(rows,key=lambda x:x.get('origin',x.get('start',0))):
  a=v.get('origin',v.get('start'));b=v.get('end')
  if v.get('status')=='conflict':counts['conflict']+=1;continue
  d=v.get('challenger' if challenger else 'direction',0)
  if not d:
   counts['abstained']+=1;continue
  if a<last:counts['overlap_excluded']+=1;continue
  last=b
  if 'actual' not in v:
   counts['pending']+=1;continue
  counts['settled_directional']+=1;counts['correct']+=int(v.get('challenger_correct' if challenger else 'correct') is True)
  if challenger and v.get('paired'):
   counts['paired']+=1;counts['challenger_paired_correct']+=int(v.get('challenger_correct') is True);counts['incumbent_paired_correct']+=int(v.get('incumbent_correct') is True)
 return counts

def read(root):
 m3={};m5={};native={}
 for p in sorted((root/'freshlock').glob('*/m3_shadow.json')):
  try:
   v=json.loads(p.read_text());a=int(v['origin']);issued=int(datetime.datetime.fromisoformat(v['issued']).timestamp()*1000)
   if v['scope']!='M3_next_body_opening_research_only' or not 0<=issued-a*1000<30000 or not 0<=issued-int(v['quote_src'])<=15000:continue
   row=dict(origin=a,end=int(v['end']),incumbent=v['incumbent'],challenger=v['challenger'],paired=bool(v['incumbent'] and v['challenger']),status='pending_or_missing')
   add(m3,a,row,['origin','end','incumbent','challenger','paired'])
  except (ValueError,KeyError,TypeError):continue
 for p in sorted((root/'freshlock').glob('*/m5_open_shadow.json')):
  try:
   v=json.loads(p.read_text());a=int(v['origin'])*1000;issued=int(datetime.datetime.fromisoformat(v['issued']).timestamp()*1000)
   if v['scope']!='M5_opening_endpoint_research_only' or not 0<=issued-a<30000 or not 0<=issued-int(v['quote_src'])<=15000:continue
   for h in v['horizons']:
    row=dict(origin=a,end=int(h['end'])*1000,anchor=v['anchor'],incumbent=h['incumbent'],challenger=h['challenger'],paired=bool(h['incumbent'] and h['challenger']),status='pending_or_missing')
    add(m5,(str(h['horizon_minutes']),a),row,['origin','end','anchor','incumbent','challenger','paired'])
  except (ValueError,KeyError,TypeError):continue
 for p in sorted((root/'m3open1231').glob('settled_m3_*.json')):
  try:v=json.loads(p.read_text())
  except ValueError:continue
  if not isinstance(v,dict) or 'origin' not in v:continue
  add(m3,v['origin'],v,['origin','end','incumbent','challenger','paired'])
 for p in sorted((root/'freshlock').glob('*/settled_m5_open_*.json')):
  try:d=json.loads(p.read_text())
  except ValueError:continue
  for h,v in d.items():
   add(m5,(h,v['origin']),v,['origin','end','anchor','incumbent','challenger','paired'])
 for p in sorted((root/'freshlock').glob('*/settled_native_*.json')):
  log=p.parent/'incumbent.log'
  if not log.exists() or not any(l.startswith('EMITTED ') for l in log.read_text().splitlines()):continue
  try:d=json.loads(p.read_text())
  except ValueError:continue
  for tf,v in d.items():
   add(native,(tf,v['kind'],v['model'],v['start']),v,['start','end','kind','model','direction'])
 result={'M3_opening':score(m3.values()),'M5_opening':{},'native_emitted_only':{}}
 for h in sorted({h for h,_ in m5}):result['M5_opening'][h]=score(v for (hh,_),v in m5.items() if hh==h)
 for k in sorted({(tf,kind,model) for tf,kind,model,_ in native}):result['native_emitted_only']['/'.join(k)]=score((v for (tf,kind,model,_),v in native.items() if (tf,kind,model)==k),False)
 return result
if __name__=='__main__':print(json.dumps(read(Path(sys.argv[1])),indent=2))
