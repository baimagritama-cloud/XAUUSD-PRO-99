"""Synthetic settlement validation only; no market outcome record."""
import unittest,datetime,copy
from settle_m3_shadow import settle,MODEL
class SettleTests(unittest.TestCase):
 def test_pair_and_revised_open(self):
    t=1800000000;iso=lambda s:datetime.datetime.fromtimestamp(s,datetime.timezone.utc).isoformat()
    lock=dict(scope='M3_next_body_opening_research_only',model_sha256=MODEL,origin=t,end=t+180,issued=iso(t+8),received=(t+5)*1000,quote_src=(t+7)*1000,opening_print=100.,incumbent=1,challenger=-1)
    bars=[dict(openTime=iso(t+60*i),open=100-i*.3,high=100.2-i*.3,low=99.5-i*.3,close=99.7-i*.3,isOpen=False) for i in range(3)]
    d=dict(symbol='XAUUSD',interval='1m',bars=bars)
    result=settle(lock,d,(t+181)*1000);self.assertEqual(result['actual'],-1);self.assertTrue(result['challenger_correct']);self.assertFalse(result['incumbent_correct'])
    changed=copy.deepcopy(d);changed['bars'][0]['open']=100.01
    with self.assertRaisesRegex(AssertionError,'opening print revised'):settle(lock,changed,(t+181)*1000)
    with self.assertRaises(AssertionError):settle(lock,d,(t+179)*1000)
    d['bars'].pop()
    with self.assertRaisesRegex(AssertionError,'incomplete'):settle(lock,d,(t+181)*1000)
if __name__=='__main__':unittest.main()
