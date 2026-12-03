import unittest
from local_biquote_evtradelabs_compare import coverage

class CoverageTest(unittest.TestCase):
    def test_disjoint(self):
        x=coverage({0:None,900:None},{3600:None,4500:None},900)
        self.assertEqual(x['bridge_missing_slots'],2)
        self.assertEqual(x['exact_overlap'],0)
        self.assertEqual(x['union_missing_slots'],2)
        self.assertFalse(x['production_approved'])
        self.assertFalse(x['calendar_verified'])
    def test_overlap(self):
        x=coverage({0:None,900:None},{900:None,1800:None},900)
        self.assertEqual(x['exact_overlap'],1)
        self.assertEqual(x['bridge_missing_slots'],0)
        self.assertEqual(x['union_gap_count'],0)
    def test_empty(self):
        with self.assertRaises(ValueError): coverage({}, {900:None},900)

if __name__=='__main__': unittest.main()
