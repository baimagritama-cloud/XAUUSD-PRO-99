"""Deterministic causality fixtures, not real market evidence."""
from pathlib import Path
import sys
sys.argv.insert(1,'unused-private-archive')
src=Path(__file__).with_name('target_residual.py').read_text()
exec(src[:src.index('ev=archive();')])
class Fixed:
 classes_=np.array([-1,0,1])
 def predict_proba(self,x):return np.tile([.46,.08,.46],(len(x),1))
x=np.ones((6,4));t=np.arange(6)*60+900;y=np.array([1,1,-1,1,-1,1]);end=t+60
p,c=online(Fixed(),x,y,t,end,.4)
z=y.copy();z[3:]*=-1
p2,c2=online(Fixed(),x,z,t,end,.4)
assert np.array_equal(p[:4],p2[:4]) and np.array_equal(c[:4],c2[:4])
end=t+200
p,c=online(Fixed(),x,y,t,end,.4);p2,c2=online(Fixed(),x,-y,t,end,.4)
assert np.array_equal(p[:4],p2[:4]) and np.array_equal(c[:4],c2[:4])
p3,c3=online(Fixed(),x[:1],y[:1],t[:1],end[:1],.4)
assert p3[0]==p[0] and c3[0]==c[0]
print('3 chronological and independent reset checks PASS')
