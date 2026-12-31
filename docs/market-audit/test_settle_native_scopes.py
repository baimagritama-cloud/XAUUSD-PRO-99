import datetime as dt,json,pathlib,tempfile,unittest
from settle_native_scopes import settle
P=pathlib.Path
def iso(t):return dt.datetime.fromtimestamp(t/1000,dt.timezone.utc).isoformat()
class Test(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory();self.w=P(self.tmp.name)/'locked';self.old=self.w/'prospective';self.old.mkdir(parents=True);self.actual=P(self.tmp.name)/'actual';self.actual.mkdir();self.start=1798695600000
  self.prev=[self.bar(self.start-i*60000,100,101) for i in range(2,0,-1)];self.future=[self.bar(self.start,100,101),self.bar(self.start+60000,101,102)]
  self.write(self.old,self.prev+[dict(self.future[0],isOpen=True)],self.start+5000)
  (self.old/'quote.json').write_text(json.dumps(dict(symbol='XAUUSD',marketState='open',stale=False,quoteAgeSeconds=1,bid=99.9,mid=100,ask=100.1,timestamp=iso(self.start+4000))))
  (self.old/'quote.received').write_text(str(self.start+5000));self.lock=self.w/'incumbent.log';self.head=f'ISSUE {iso(self.start+6000)} QUOTE {iso(self.start+4000)} MID 100\n';self.row=f'AUDIT_NEXT_CLOSE M2 BULLISH start={iso(self.start)} end={iso(self.start+120000)} model=test\n';self.lock.write_text(self.head+self.row)
 def bar(self,t,o,c):return dict(openTime=iso(t),open=o,high=max(o,c)+.1,low=min(o,c)-.1,close=c,isOpen=False)
 def write(self,folder,rows,receipt):
  (folder/'1m.json').write_text(json.dumps(dict(symbol='XAUUSD',interval='1m',bars=rows)));(folder/'1m.received').write_text(str(receipt))
 def check(self,rows=None,receipt=None):
  self.write(self.actual,self.prev+self.future if rows is None else rows,self.start+121000 if receipt is None else receipt);return settle(self.w,self.actual)
 def test_aggregate(self):self.assertTrue(self.check()['M2']['correct'])
 def test_missing(self):self.assertEqual(self.check(self.prev+self.future[:1])['M2']['status'],'pending_or_missing')
 def test_pending(self):self.assertEqual(self.check(receipt=self.start+61000)['M2']['status'],'pending_or_missing')
 def test_revised_anchor(self):self.assertEqual(self.check([dict(self.prev[0],close=100.8),self.prev[1]]+self.future)['M2']['status'],'pending_or_missing')
 def test_revised_anchor_component(self):self.assertEqual(self.check([dict(self.prev[0],high=103),self.prev[1]]+self.future)['M2']['status'],'pending_or_missing')
 def test_revised_open(self):self.assertEqual(self.check(self.prev+[dict(self.future[0],open=100.05),self.future[1]])['M2']['status'],'pending_or_missing')
 def test_abstained(self):self.lock.write_text(self.head+self.row.replace('BULLISH','MIXED'));self.assertIsNone(self.check()['M2']['correct']);self.assertEqual(self.check()['M2']['status'],'abstained')
 def test_late(self):
  self.lock.write_text(self.head.replace(iso(self.start+6000),iso(self.start+31000))+self.row)
  with self.assertRaises(AssertionError):self.check()
 def test_m1_mid(self):self.lock.write_text(self.head+f'M1 EVALUATED bullish anchor=100 end={iso(self.start+60000)} model=test\n');z=self.check();self.assertEqual(z['M1']['kind'],'ISSUE_MID');self.assertTrue(z['M1']['correct'])
 def tearDown(self):self.tmp.cleanup()
if __name__=='__main__':unittest.main()
