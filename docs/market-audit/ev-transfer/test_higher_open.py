import sys,unittest
sys.argv[1:]=['unused']
from higher_open import *
class CausalOpening(unittest.TestCase):
 def fixture(self,base,target):
  # deterministic varied ranges, nonzero scale, aligned UTC timestamps
  t=target*100+np.arange(150)*base
  o=100+np.arange(150)*.1+np.sin(np.arange(150)*.9)
  c=o+.3*np.cos(np.arange(150)*.3)
  return validate(pd.DataFrame(dict(ts=t,o=o,c=c,h=np.maximum(o,c)+.4,l=np.minimum(o,c)-.4)),base)
 def test_all_scopes(self):
  for base,target in [(300,1800),(900,3600),(900,14400)]:
   with self.subTest(base=base,target=target):
    b=self.fixture(base,target);n=aggregate(b,base,target)
    X,y,t=opening(b,n,base,target)
    self.assertGreater(len(t),4)
    origin=t[4]; i=np.where(t==origin)[0][0]
    # Mutate interior/last prices of target constituents only; keep first open fixed.
    b2=b.copy();m=(b2.ts>=origin)&(b2.ts<origin+target)
    b2.loc[m,'h']+=4;b2.loc[m,'l']-=2;b2.loc[m,'c']=b2.loc[m,'o']+2
    n2=aggregate(b2,base,target);X2,y2,t2=opening(b2,n2,base,target)
    np.testing.assert_array_equal(X[i],X2[np.where(t2==origin)[0][0]])
    self.assertNotIn(origin,opening(b2,n,base,target)[2])
    # Missing prior lower candle must not produce target forecast.
    b3=b[b.ts!=origin-base*3];self.assertNotIn(origin,opening(b3,n,base,target)[2])
    # Change only first opening print, still causal with matched target OHLC.
    b4=b.copy();b4.loc[b4.ts==origin,'o']+=.1
    n4=aggregate(b4,base,target);X4,_,t4=opening(b4,n4,base,target)
    self.assertFalse(np.array_equal(X[i],X4[np.where(t4==origin)[0][0]]))
if __name__=='__main__':unittest.main(argv=['test'],verbosity=2)
