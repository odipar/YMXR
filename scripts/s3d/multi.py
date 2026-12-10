"""Rows starting a source that plays once on several effects: usage multi.py tune..."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
for p in sys.argv[1:]:
    try:
        r = info(p)
    except Exception as e:
        print('%-44s %s' % (os.path.basename(p)[:44], str(e)[:60])); continue
    if r is None:
        continue
    file, bound, tune = r
    once = {n for n, s in enumerate(tune.sources) if s and s[2] == s[1] and s[1] > 1}
    multi, total, kinds = [], 0, {}
    for k, row in enumerate(tune.rows):
        n = []
        for i in range(4):
            c = 14 + 4 * i
            src, ctl = row[c + 1], row[c + 2]
            if src & 0x80 and (src & 0x7F) in once:
                n.append(i)
                key = 'reset+b5' if ctl & 0xE0 == 0xE0 else ('ctl %02x' % (ctl & 0xE0))
                kinds[key] = kinds.get(key, 0) + 1
        total += len(n)
        if len(n) > 1:
            multi.append((k, n))
    print('%-44s rate %d once %s starts %d %s multi %d %s' % (os.path.basename(p)[:44], tune.rate, sorted(once), total, kinds, len(multi), multi[:4]))
