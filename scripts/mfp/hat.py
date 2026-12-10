"""The Hatari probe: Hatari's ticks a frame by effect against the three
models the pass ran beside each other on the same trace: new (the change),
old (the old Hatari pass, scaled), oldu (the old unicorn run, unscaled)."""
import json
import sys
from collections import defaultdict

NAMES = ("new", "old", "oldu")
for path in sys.argv[1:]:
    rows = defaultdict(dict)
    for line in open(path):
        r = json.loads(line)
        if r[1] != "h":
            continue
        f, i, got, wants = r[0], r[2], r[3], r[4]
        rows[(f, i)] = (got, wants or [0, 0, 0])
    effects = sorted({i for _, i in rows})
    print("=== %s: %d frames" % (path.split("/")[-1], len({f for f, _ in rows})))
    for i in effects:
        keys = sorted(k for k in rows if k[1] == i)
        got = sum(rows[k][0] for k in keys)
        line = "  effect %d: Hatari %d" % (i, got)
        for m, name in enumerate(NAMES):
            want = sum(rows[k][1][m] for k in keys)
            off = sum(1 for k in keys if rows[k][1][m] != rows[k][0])
            far = sum(1 for k in keys if abs(rows[k][1][m] - rows[k][0]) > 1)
            # the largest running difference of the cumulative counts
            run, worst = 0, 0
            for k in keys:
                run += rows[k][1][m] - rows[k][0]
                worst = max(worst, abs(run))
            line += "; %s %d (%d frames off, %d by 2+, drift at most %d)" % (
                name, want, off, far, worst)
        print(line)
    if len(sys.argv) > 1 and "-v" in sys.argv:
        pass
