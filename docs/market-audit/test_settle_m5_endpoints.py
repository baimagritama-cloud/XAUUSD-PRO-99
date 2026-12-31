import importlib.util, tempfile, unittest, pathlib, json, shutil
from settle_m5_endpoints import settle
P=pathlib.Path
class Fixture(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory();self.p=P(self.tmp.name);self.w=self.p/'origin';(self.w/'prospective').mkdir(parents=True)
  self.o=1798693500000
  def bar(t,c):
   return {'openTime':__import__('datetime').datetime.fromtimestamp(t/1000,__import__('datetime').timezone.utc).isoformat(),'open':3576,'high':3579,'low':3560,'close':c,'isOpen':False}
  self.rows=[bar(self.o-300000,3576.104)]+[bar(self.o+i*300000,3575-i) for i in range(6)]
  (self.w/'prospective/5m.json').write_text(json.dumps({'symbol':'XAUUSD','interval':'5m','bars':self.rows[:1]}));(self.w/'prospective/5m.received').write_text(str(self.o+7759));(self.w/'prospective/quote.json').write_text(json.dumps({'symbol':'XAUUSD','marketState':'open','stale':False,'quoteAgeSeconds':2,'timestamp':'2026-12-31T05:05:07Z','bid':3576.375,'ask':3576.515,'mid':3576.445}));(self.w/'prospective/quote.received').write_text(str(self.o+7759));(self.w/'incumbent.log').write_text('ISSUE 2026-12-31T05:05:09.511Z QUOTE 2026-12-31T05:05:07Z MID 3576.445\nM5_HORIZON 10 1 anchor=3576.104 cutoff=2026-12-31T05:05:00Z end=2026-12-31T05:15:00Z\nM5_HORIZON 15 1 anchor=3576.104 cutoff=2026-12-31T05:05:00Z end=2026-12-31T05:20:00Z\nM5_HORIZON 30 1 anchor=3576.104 cutoff=2026-12-31T05:05:00Z end=2026-12-31T05:35:00Z\nNEXT_CLOSE M5 BULLISH start=2026-12-31T05:05:00Z end=2026-12-31T05:10:00Z')
 def run_rows(self,rows,elapsed=1800001):
  p=self.p/'native.json';r=self.p/'native.received';p.write_text(json.dumps({'symbol':'XAUUSD','interval':'5m','bars':rows}));r.write_text(str(self.o+elapsed));return settle(self.w,p,r)
 def test_all(self):
  s=self.run_rows(self.rows);self.assertEqual(set(s),{5,10,15,30});self.assertTrue(all(not x['correct'] for x in s.values()))
 def test_pending(self):
  s=self.run_rows(self.rows,1500001);self.assertEqual(s[30]['status'],'pending_or_missing');self.assertEqual(s[15]['status'],'settled')
 def test_gap(self):
  s=self.run_rows(self.rows[:2]+self.rows[3:]);self.assertEqual(s[5]['status'],'settled');self.assertEqual(s[10]['status'],'pending_or_missing')
 def test_conflict(self):
  rows=self.rows+[dict(self.rows[2],close=3576)];self.assertEqual(self.run_rows(rows)[10]['status'],'pending_or_missing')
 def test_anchor(self):
  with self.assertRaises(AssertionError):self.run_rows([dict(self.rows[0],close=3577)]+self.rows[1:])
 def test_late(self):
  p=self.w/'incumbent.log';p.write_text(p.read_text().replace('05:05:09.511','05:05:39.511'))
  with self.assertRaises(AssertionError):self.run_rows(self.rows)
 def tearDown(self):self.tmp.cleanup()
if __name__=='__main__':unittest.main()
