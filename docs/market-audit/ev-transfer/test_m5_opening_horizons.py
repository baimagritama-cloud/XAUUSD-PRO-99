"""Synthetic causal endpoint invariance and native-anchor mismatch fixtures only."""
import sys
sys.argv.insert(1,'unused-private-archive')
from m5_opening_horizons import *
base=1_800_000_000
r=pd.DataFrame([dict(ts=base+60*i,o=100+.01*i,h=100+.01*i+.2,l=100+.01*i-.2,c=100+.01*i+.08) for i in range(150)])
for h in [2,3,6]:
 native=aggregate(r,60,300);x,y,t,e=m5_features(r,native,h);assert len(t)>0
 # Change only last future close and low to flip the final target label.
 z=r.copy();z.loc[149,'c']=98.;z.loc[149,'l']=97.9;xn,yn,tn,en=m5_features(z,aggregate(z,60,300),h)
 assert np.array_equal(t,tn) and np.array_equal(x[-1],xn[-1]) and y[-1]!=yn[-1]
 # Opening print causally changes feature, not future closing result.
 z=r.copy();idx=int((t[-1]-base)//60);z.loc[idx,'o']+=.02;xn,yn,tn,en=m5_features(z,aggregate(z,60,300),h);assert not np.array_equal(x[-1],xn[-1])
 # Native prior close mismatch excludes the affected row, no source mixing.
 b=native.copy();b.loc[b.ts==t[-1]-300,'c']+=.01;xn,yn,tn,en=m5_features(r,b,h);assert t[-1] not in tn
print('Nine M5 causal endpoint, opening and exact-anchor fixtures PASS')
