"""Pure invariance checks. Synthetic fixtures never counted as market evidence."""
import sys
from pathlib import Path
sys.argv.insert(1,'unused-private-archive')
src=Path(__file__).with_name('adaptive_specialists.py').read_text()
exec(src[:src.index('ev=archive();')])
r=np.ones((5,len(NAMES)),int);r[:,1::2]=-1
g=np.zeros(5,int); y=np.array([1,1,-1,1,-1])
t=np.arange(5)*60+1000; end=t+60
prior=(np.full((12,len(NAMES)),15.),np.full((12,len(NAMES)),30.))
a=run(prior,r,g,y,t,end,32,.0,True)
changed=y.copy();changed[3:]*=-1
b=run(prior,r,g,changed,t,end,32,.0,True)
assert np.array_equal(a[0][:4],b[0][:4])
assert np.array_equal(a[2][:4],b[2][:4])
# Unsettled first and second targets cannot affect the third reading.
end2=t+200
c=run(prior,r,g,y,t,end2,32,.0,True)
d=run(prior,r,g,-y,t,end2,32,.0,True)
assert np.array_equal(c[2][:4],d[2][:4])
# Input priors are immutable; scopes do not share updates.
assert np.array_equal(prior[0],np.full((12,len(NAMES)),15.))
assert np.array_equal(prior[1],np.full((12,len(NAMES)),30.))
# Incomplete holiday weeks excluded; Sunday's separate daily observation not
# incorrectly counted as a sixth weekday in the UTC proxy.
ts=pd.Timestamp('2026-01-05T00:00:00Z').timestamp()
df=pd.DataFrame([dict(ts=int(ts+i*86400),o=10.,h=12.,l=9.,c=11.) for i in [0,1,2,3,4,6,7,8,9,10]])
w=weekly_proxy(df);assert len(w)==1 and int(w.ts.iloc[0])==int(ts)
print('4 chronological/independence/weekly proxy checks PASS')
