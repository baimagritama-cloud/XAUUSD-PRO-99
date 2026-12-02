"""Offline session slot validator. Schedule must be independently verified."""
import datetime as dt

def audit_slots(observed, intervals):
    """Epoch seconds; half-open UTC minute intervals, no inferred closures."""
    actual = set()
    for t in observed:
        if type(t) is not int or t % 60 or t in actual:
            raise ValueError("invalid or duplicate observed minute")
        actual.add(t)
    expected = set()
    for start, end in intervals:
        if type(start) is not int or type(end) is not int or start % 60 or end % 60 or end <= start:
            raise ValueError("invalid session interval")
        slots = set(range(start, end, 60))
        if expected & slots:
            raise ValueError("overlapping session intervals")
        expected.update(slots)
    if not expected:
        raise ValueError("verified schedule required")
    return {"expected": len(expected), "observed": len(actual),
            "missing": sorted(expected-actual), "outside": sorted(actual-expected),
            "slot_match": actual == expected, "production_approved": False}

def self_test():
    assert audit_slots([0,60,180], [(0,120),(180,240)])["slot_match"]
    assert audit_slots([0,180], [(0,240)])["missing"] == [60,120]
    assert audit_slots([0,120], [(0,60)])["outside"] == [120]
    for observed, intervals in [([0,0],[(0,60)]),([1],[(0,60)]),([],[]),([] ,[(0,120),(60,180)]),([],[(0,61)])]:
        try:
            audit_slots(observed, intervals)
        except ValueError:
            continue
        raise AssertionError("invalid input accepted")
    print("PASS: 8 session slot checks; synthetic fixtures only")

if __name__ == "__main__":
    self_test()
