"""End-to-end synthetic issuer fixture; no historical/live market score or receipt."""
import unittest, tempfile, json, datetime, time, runpy, contextlib, io, sys
from pathlib import Path
from unittest.mock import patch
class IssuerTest(unittest.TestCase):
 def test_receipt(self):
    # Fixed test clock only; no fixture receipt can be read by market audit.
    origin=1_800_000_000;now=(origin+8)*1000
    assert origin%180==0
    iso=lambda sec:datetime.datetime.fromtimestamp(sec,datetime.timezone.utc).isoformat()
    with tempfile.TemporaryDirectory(prefix='m3-synthetic-smoke-') as root:
      p=Path(root)
      def write(name,value): (p/name).write_text(json.dumps(value))
      bars=[dict(openTime=iso(origin-60*(60-i)),open=100+i*.01,high=100+i*.01+.20,low=100+i*.01-.20,close=100+i*.01+.08,isOpen=False) for i in range(60)]
      bars.append(dict(openTime=iso(origin),open=100.31,isOpen=True))
      write('1m.json',dict(symbol='XAUUSD',interval='1m',bars=bars))
      write('quote.json',dict(symbol='XAUUSD',marketState='open',stale=False,quoteAgeSeconds=1,timestamp=iso(origin+7),bid=100.30,mid=100.31,ask=100.32))
      (p/'1m.received').write_text(str(now-3000));(p/'quote.received').write_text(str(now-500))
      log=p/'incumbent.log';log.write_text('NEXT_CLOSE M3 BULLISH start='+iso(origin)+' end='+iso(origin+180)+' model=FIXTURE\n')
      got=io.StringIO()
      with patch.object(time,'time_ns',return_value=now*1_000_000),patch.object(sys,'argv',['issue_m3_open_shadow.py',str(p),str(log)]),contextlib.redirect_stdout(got):
       runpy.run_path(str(Path(__file__).with_name('issue_m3_open_shadow.py')),run_name='__main__')
      a=json.loads(got.getvalue())
      self.assertEqual(a['incumbent'],1);self.assertEqual(a['origin'],origin);self.assertEqual(a['end'],origin+180)
      self.assertEqual(a['issued'],iso(origin+8));self.assertEqual(a['opening_print'],100.31)
      self.assertEqual(a['model_sha256'],'f036cf3eaf5acb91b649b972e51426e6e0866cc012a8070651eeb29b460eaeb7')
      self.assertIn(a['challenger'],(-1,0,1));self.assertAlmostEqual(sum(a['conditional_prob'].values()),1)
      # A delayed lock with a fresh quote must specifically fail issue window.
      write('quote.json',dict(symbol='XAUUSD',marketState='open',stale=False,quoteAgeSeconds=1,timestamp=iso(origin+30),bid=100.30,mid=100.31,ask=100.32))
      (p/'quote.received').write_text(str((origin+30)*1000))
      with patch.object(time,'time_ns',return_value=(origin+31)*1_000_000_000),patch.object(sys,'argv',['issue_m3_open_shadow.py',str(p),str(log)]),contextlib.redirect_stdout(io.StringIO()) as late:
       with self.assertRaisesRegex(AssertionError,"outside M3 issue window"):runpy.run_path(str(Path(__file__).with_name('issue_m3_open_shadow.py')),run_name='__main__')
       self.assertEqual(late.getvalue(),'')
if __name__=='__main__':unittest.main()
