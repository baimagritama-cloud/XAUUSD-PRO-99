import unittest
from m5_bias import *
class CausalBias(unittest.TestCase):
 def sample(self):
  p=np.tile([.43,.1,.47],(50,1));y=np.where(np.arange(50)%3==0,-1,1);t=np.arange(50)*10;end=t+10
  return p,y,t,end,np.array([-1,0,1])
 def test_future_label_invariance(self):
  p,y,t,e,c=self.sample();q,_=walk(p,y,t,e,c);z=y.copy();z[30:]*=-1;r,_=walk(p,z,t,e,c)
  np.testing.assert_allclose(q[:31],r[:31],equal_nan=True)
 def test_pending_outcome_excluded(self):
  p,y,t,e,c=self.sample();e[29]=t[31];q,n=walk(p,y,t,e,c);self.assertEqual(n[30],29);z=y.copy();z[29]*=-1;r,_=walk(p,z,t,e,c);np.testing.assert_allclose(q[30],r[30])
 def test_minimum_and_normalization(self):
  p,y,t,e,c=self.sample();before=p.copy();q,n=walk(p,y,t,e,c);self.assertTrue(np.isnan(q[:20]).all());np.testing.assert_allclose(np.sum(q[20:],axis=1),1);np.testing.assert_array_equal(p,before)
if __name__=='__main__':unittest.main(argv=['test'],verbosity=2)
