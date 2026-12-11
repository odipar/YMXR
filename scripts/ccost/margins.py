"""Margins out of a -split log: margins.py LOG [LOG2]: per tune, F + 25%
of the plain average less the over on average, and F + 40% of the plain
most less the over at most, out of the table's percentages (+-2 cycles);
with LOG2, the two side by side; F in the environment replaces the log's F."""
import os, sys, re
FIX = os.environ.get("F")
def read(path):
    rows, f = {}, None
    for line in open(path, errors='replace'):
        m = re.match(r'^F: (\d+) cycles', line)
        if m:
            f = int(m.group(1))
        p = line.rstrip().split()
        if len(p) >= 9 and p[-1].endswith('%') and p[-2].endswith('%'):
            try:
                avg, most = float(p[-8]), float(p[-7])
                sa, sm = float(p[-2][:-1]) / 100, float(p[-1][:-1]) / 100
            except ValueError:
                continue
            rows[line[:34].strip()] = (avg, most, sa, sm)
    if FIX:
        f = int(FIX)
    out = {}
    for k, (avg, most, sa, sm) in rows.items():
        out[k] = (round(f + 0.25 * avg - avg * sa), round(f + 0.40 * most - most * sm))
    return out
a = read(sys.argv[1])
b = read(sys.argv[2]) if len(sys.argv) > 2 else {}
for k in a:
    print('%-34s %6d %6d' % (k, *a[k]), ('| %6d %6d' % b[k]) if k in b else '')
