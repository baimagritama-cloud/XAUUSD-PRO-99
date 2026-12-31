"""Synthetic fixtures only; never counted as market outcomes."""
import tempfile,unittest,json,datetime
from pathlib import Path
from settle_m5_open_shadow import settle,DIGESTS
I=lambda t:datetime.datetime.fromtimestamp(t/1000,datetime.timezone.utc).isoformat()
class Test(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory();self.w=Path(self.tmp.name)/'lock';self.old=self.w/'prospective';self.old.mkdir(parents=True);self.t=1798699200000
  self.issue=self.t+10000;src=self.t+5000
  self.b=[self.bar(self.t-300000,100,100)]+[self.bar(self.t+k*300000,100,99) for k in range(6)]
  for i in ['1m','5m']:
   (self.old/(i+'.json')).write_text(json.dumps(dict(symbol='XAUUSD',interval=i,bars=self.b[:1]+[dict(self.b[1],isOpen=True)])));(self.old/(i+'.received')).write_text(str(self.t+6000))
  (self.old/'quote.json').write_text(json.dumps(dict(symbol='XAUUSD',marketState='open',stale=False,quoteAgeSeconds=1,bid=99.9,mid=100,ask=100.1,timestamp=I(src))));(self.old/'quote.received').write_text(str(self.t+6000));self.lock=dict(scope='M5_opening_endpoint_research_only',issued=I(self.issue),origin=self.t//1000,anchor=100,opening_print=100,quote_src=src,received1m=self.t+6000,received5m=self.t+6000,quote_mid=100,horizons=[dict(horizon_minutes=h,end=self.t//1000+h*60,incumbent=0,challenger=-1,model_sha256=v) for h,v in DIGESTS.items()]);self.write_lock();(self.w/'incumbent.log').write_text('\n'.join(f'M5_HORIZON {h} 0 anchor=100 cutoff={I(self.t)} end={I(self.t+h*60000)}' for h in DIGESTS))
 def bar(self,t,o,c):return dict(openTime=I(t),open=o,high=max(o,c)+.2,low=min(o,c)-.2,close=c,isOpen=False)
 def write_lock(self):(self.w/'m5_open_shadow.json').write_text(json.dumps(self.lock))
 def run_rows(self,b=None,elapsed=1800001):
  p=self.w/'native.json';r=self.w/'native.received';p.write_text(json.dumps(dict(symbol='XAUUSD',interval='5m',bars=self.b if b is None else b)));r.write_text(str(self.t+elapsed));return settle(self.w,p,r)
 def test_coverage(self):
  z=self.run_rows();self.assertTrue(all(x['challenger_correct'] and x['incumbent_correct'] is None and not x['paired'] for x in z.values()))
 def test_pending(self):self.assertEqual(self.run_rows(elapsed=900001)[30]['status'],'pending_or_missing')
 def test_gap(self):self.assertEqual(self.run_rows(self.b[:2]+self.b[3:])[10]['status'],'pending_or_missing')
 def test_revised_open(self):self.assertEqual(self.run_rows([self.b[0],dict(self.b[1],open=99.95)]+self.b[2:])[10]['status'],'pending_or_missing')
 def test_model_hash(self):
  self.lock['horizons'][0]['model_sha256']='bad';self.write_lock()
  with self.assertRaises(AssertionError):self.run_rows()
 def tearDown(self):self.tmp.cleanup()
if __name__=='__main__':unittest.main()
