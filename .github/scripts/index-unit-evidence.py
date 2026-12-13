import pathlib
import xml.etree.ElementTree as ET
import json

files = sorted(pathlib.Path("app/build/test-results/testDebugUnitTest").glob("*.xml"))
totals = dict(tests=0, failures=0, errors=0, skipped=0)
suites = []
for path in files:
    root = ET.parse(path).getroot()
    counts = {key: int(root.get(key, "0")) for key in totals}
    for key, value in counts.items():
        totals[key] += value
    suites.append({"name": root.get("name"), **counts})
report = {"status": "INDEX_ONLY" if files else "MISSING", **totals, "suites": suites}
out = pathlib.Path("artifacts/diagnostics/unit-test-index.json")
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps(report, indent=2))
print("UNIT_TEST_INDEX", json.dumps(report))
