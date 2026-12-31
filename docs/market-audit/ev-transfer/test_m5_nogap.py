import sys,unittest
sys.argv[1:]=['unused-private-archive']
from m5_nogap import *
class Ablation(unittest.TestCase):
 def test_only_gap_excluded(self):
  x=np.arange(16).reshape(2,8);z=without_gap(x)
  np.testing.assert_array_equal(z,x[:,[0,1,2,3,4,6,7]])
 def test_gap_mutation_invariant(self):
  x=np.arange(16).reshape(2,8);y=x.copy();y[:,-3]+=500
  np.testing.assert_array_equal(without_gap(x),without_gap(y))
 def test_input_unchanged(self):
  x=np.arange(16).reshape(2,8);y=x.copy();without_gap(x)[:]=0
  np.testing.assert_array_equal(x,y)
if __name__=='__main__':unittest.main(argv=['test'],verbosity=2)
