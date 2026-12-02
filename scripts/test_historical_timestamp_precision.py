import unittest
import tempfile
import gzip
import json
import subprocess
import sys
from pathlib import Path

class TimestampTests(unittest.TestCase):
    def run_case(self, ts, date):
        with tempfile.TemporaryDirectory() as tmp:
            p=Path(tmp)
            row=dict(ts=ts,o=2,h=3,l=1,c=2,ao=2,ah=3,al=1,ac=2)
            with gzip.open(p/'candidate.gz','wt') as f: json.dump([row],f)
            (p/'ref.json').write_text(json.dumps(dict(symbol='XAUUSD',interval='1d',bars=[dict(openTime=date,open=2,high=3,low=1,close=2,isOpen=False)])))
            return subprocess.run([sys.executable,str(Path(__file__).with_name('local_biquote_evtradelabs_compare.py')),str(p/'candidate.gz'),'--reference',str(p/'ref.json')],capture_output=True,text=True)
    def test_fractional_candidate(self):
        r=self.run_case(1767225600.5,'2026-01-01T00:00:00Z')
        self.assertNotEqual(r.returncode,0)
        self.assertIn('Noninteger candidate timestamp',r.stderr)
    def test_fractional_reference(self):
        r=self.run_case(1767225600,'2026-01-01T00:00:00.5Z')
        self.assertNotEqual(r.returncode,0)
        self.assertIn('Fractional reference timestamp',r.stderr)
    def test_exact(self):
        r=self.run_case(1767225600,'2026-01-01T00:00:00Z')
        self.assertEqual(r.returncode,0,r.stderr)
        self.assertEqual(json.loads(r.stdout)['overlap'],1)

if __name__=='__main__': unittest.main()
