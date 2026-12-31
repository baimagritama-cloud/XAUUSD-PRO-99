"""Synthetic bounded observation fixtures, not real market results."""
import datetime as dt,json,tempfile,unittest
from pathlib import Path
from audit_chart_range import audit
I=lambda t:dt.datetime.fromtimestamp(t/1000,dt.timezone.utc).isoformat()
class Test(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory();p=Path(self.tmp.name);self.w=p/'lock';self.old=self.w/'prospective';self.old.mkdir(parents=True);self.actual=p/'actual';self.actual.mkdir();self.t=1798698000000;self.start=self.t+5000;self.end=self.start+900000
  (self.old/'quote.json').write_text(json.dumps(dict(symbol='XAUUSD',marketState='open',stale=False,quoteAgeSeconds=1,bid=99.9,mid=100,ask=100.1,timestamp=I(self.t+4000))));(self.old/'quote.received').write_text(str(self.t+4500))
  (self.w/'incumbent.log').write_text(f'ISSUE {I(self.start)} QUOTE {I(self.t+4000)} MID 100\nCHART_READING M15 BULLISH anchor=100 target=102 issue={I(self.start)} anchorAt={I(self.t+4000)} expires={I(self.end)} model=test\nEMITTED {I(self.start+100)}\n')
 def bar(self,t,lo,hi):return dict(openTime=I(t),open=(lo+hi)/2,high=hi,low=lo,close=(lo+hi)/2,isOpen=False)
 def run_rows(self,rows,receipt=None):
  (self.actual/'1m.json').write_text(json.dumps(dict(symbol='XAUUSD',interval='1m',bars=rows)));(self.actual/'1m.received').write_text(str(self.t+960001 if receipt is None else receipt));return audit(self.w,self.actual)['M15']
 def test_positive(self):self.assertEqual(self.run_rows([self.bar(self.t+900000,101,102)])['bound'],'positive')
 def test_negative(self):self.assertFalse(self.run_rows([self.bar(self.t+900000,98,99)])['direction_consistent_with_bound'])
 def test_straddle(self):self.assertIsNone(self.run_rows([self.bar(self.t+900000,99,101)])['direction_consistent_with_bound'])
 def test_incomplete(self):self.assertEqual(self.run_rows([self.bar(self.t+900000,101,102)],self.t+900001)['status'],'pending_or_missing')
 def test_conflicting(self):self.assertEqual(self.run_rows([self.bar(self.t+900000,101,102),self.bar(self.t+900000,98,99)])['status'],'pending_or_missing')
 def test_interior(self):
  a=self.run_rows([self.bar(self.t+60000,100,103),self.bar(self.t+900000,101,102)]);self.assertTrue(a['interior_ohlc_cross']);self.assertFalse(a['interior_complete'])
 def test_boundary_not_interior(self):
  a=self.run_rows([self.bar(self.t,100,103),self.bar(self.t+900000,101,103)]);self.assertFalse(a['interior_ohlc_cross'])
 def tearDown(self):self.tmp.cleanup()
if __name__=='__main__':unittest.main()
