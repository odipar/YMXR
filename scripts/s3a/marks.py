"""Sources that play once: R, and the row of the first value with bit 7 in
column 0. usage marks.py tune..."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3a/tools')
from common import *
for p in sys.argv[1:]:
    try:
        r = info(p)
    except Exception as e:
        continue
    if r is None:
        continue
    file, bound, tune = r
    out = []
    for n, s in enumerate(tune.sources):
        if s and s[2] == s[1] and s[1] > 1 and s[3]:
            col = s[3][0]
            first = next((k for k, v in enumerate(col) if v & 0x80), None)
            out.append((n, s[1], len(s[3]), tune.counted[n - 1] if n - 1 < len(tune.counted) else None, first))
    if out:
        print('%-40s %s' % (os.path.basename(p)[:40], out[:8]))
