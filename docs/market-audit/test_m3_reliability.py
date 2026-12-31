import unittest
from m3_reliability import *
class Reliability(unittest.TestCase):
 def test_neutral_incorrect(self):
  x=metric([({-1:.45,0:.1,1:.45},1,0)])
  self.assertEqual(x['correct'],0);self.assertEqual(x['n'],1)
 def test_bins_nonoverlap(self):
  r=report([({-1:.4,0:.1,1:.5},1,1),({-1:.45,0:.1,1:.45},-1,1)])
  self.assertEqual(sum(x['n'] for x in r['bins'].values()),2)
 def test_empty_unavailable(self):
  self.assertIsNone(metric([])['average_model_score'])
if __name__=='__main__':unittest.main()
