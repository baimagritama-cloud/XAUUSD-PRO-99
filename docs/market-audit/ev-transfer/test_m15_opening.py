"""Synthetic causal invariance fixture only; not counted as market accuracy."""
from pathlib import Path
import sys
sys.argv.insert(1,'unused-private-archive')
src=Path(__file__).with_name('m15_opening.py').read_text()
exec(src[:src.index('ev=archive()[300]')])
t=1_800_000_000 # exact UTC minute and fifteen-minute bucket
d=pd.DataFrame([dict(ts=t+300*i,o=100+i*.01,h=100+i*.01+.20,l=100+i*.01-.20,c=100+i*.01+.08) for i in range(63)])
x,y,t0=m15_features(d)
# Last 15-minute candle body changes; opening print of that candle remains.
e=d.copy();e.loc[62,'c']=e.loc[62,'o']-.15
xx,yy,t1=m15_features(e)
assert np.array_equal(t0,t1)
assert np.array_equal(x[-1],xx[-1]), 'future current-candle close affected issued feature'
assert y[-1]!=yy[-1], 'fixture must actually change label'
# Target opening print is an observed issuance-time input, not a future close.
e=d.copy();e.loc[60,'o']+=.02
xx,yy,t1=m15_features(e)
assert not np.array_equal(x[-1],xx[-1])
print('3 M15 opening/body causality checks PASS')
# Independently reconstructed issuance vector equals retrospective features.
origin=int(t0[-1]);prefix=d[d.ts<origin].copy()
qf=micro_three(prefix);qf=qf[qf.ts==origin]
z=qf.drop(columns=['ts','prev_close','scale','complete']).copy()
z['open_gap']=(float(d[d.ts==origin].o.iloc[0])-qf.prev_close)/qf.scale
z['hour_sin']=np.sin(2*np.pi*(origin%86400)/86400)
z['hour_cos']=np.cos(2*np.pi*(origin%86400)/86400)
assert np.array_equal(z.clip(-12,12).to_numpy(np.float32)[0],x[-1])
print('4th check: exact opening-prefix vector parity PASS')
