import unittest
from source_group_audit import audit
class Audit(unittest.TestCase):
 def test_conflicting_and_repeat(self):
  s=audit(['1000\t1100\t10','1000\t1200\t11','2000\t2100\t12','2000\t2200\t12'])
  self.assertEqual(s['distinct_prices_same_source'],1);self.assertEqual(s['same_price_duplicate_groups'],1)
 def test_gap_and_regression(self):
  s=audit(['1000\t1200\t10','12000\t12500\t11','11000\t13000\t12'])
  self.assertEqual(s['source_regressions'],1);self.assertEqual(s['max_source_gap_ms'],10000)
 def test_invalid_and_range(self):
  s=audit(['1000\t900\t10','2000\t2100\t11','3000\t3100\t12'],2000,3000)
  self.assertEqual(s['invalid_rows'],1);self.assertEqual(s['valid_received'],1)
if __name__=='__main__':unittest.main()
