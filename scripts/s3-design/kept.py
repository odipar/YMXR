"""Starts of a source that plays once, by the place they take: usage kept.py tune..."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3-design/tools')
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
    zero = kept = 0
    keptrows = []
    for k, row in enumerate(tune.rows):
        for i in range(4):
            c = 14 + 4 * i
            src, ctl = row[c + 1], row[c + 2]
            if src & 0x80 and (src & 0x7F) in once:
                if ctl & 0x80 and ctl & 0x20:
                    zero += 1
                else:
                    kept += 1
                    keptrows.append((k, i))
                kind = 'reset' if ctl & 0xC0 == 0xC0 else ('select' if ctl & 0x80 else 'running')
                if kind != 'reset':
                    keptrows.append((k, i, kind, '%02x' % ctl, '%02x' % row[c + 3]))
    if once:
        print('%-44s once sources %s: starts at row 0 %d, place kept %d %s' % (
            os.path.basename(p)[:44], sorted(once), zero, kept, keptrows[:6]))
