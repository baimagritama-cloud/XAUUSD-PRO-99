import unittest
from summarize_locked import *
def row(a,b,p=1,actual=1,inc=0):
 return dict(origin=a,end=b,challenger=p,incumbent=inc,paired=bool(inc),actual=actual,challenger_correct=p==actual,incumbent_correct=inc==actual if inc else None)
class Summary(unittest.TestCase):
 def test_duplicate_no_double_count(self):
  r={};a=row(0,30);add(r,0,a,['origin','end','challenger']);add(r,0,dict(a,receipt=99),['origin','end','challenger']);self.assertEqual(score(r.values())['correct'],1)
 def test_conflict_withheld(self):
  r={};add(r,0,row(0,30),['origin','end','challenger']);add(r,0,row(0,30,actual=-1),['origin','end','challenger']);self.assertEqual(score(r.values())['conflict'],1)
 def test_overlap_before_outcome(self):
  s=score([row(0,30,actual=-1),row(20,50),row(30,60)])
  self.assertEqual((s['correct'],s['settled_directional'],s['overlap_excluded']),(1,2,1))
 def test_pending_reserves_horizon(self):
  a=dict(origin=0,end=30,challenger=1,incumbent=0,paired=False);s=score([a,row(20,50),row(30,60)])
  self.assertEqual((s['pending'],s['correct'],s['overlap_excluded']),(1,1,1))
 def test_unpaired_excluded_from_pair(self):
  s=score([row(0,30,inc=0),row(30,60,inc=-1)])
  self.assertEqual((s['correct'],s['paired'],s['challenger_paired_correct'],s['incumbent_paired_correct']),(2,1,1,0))
if __name__=='__main__':unittest.main()
