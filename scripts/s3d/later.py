"""Rows that change the timer of a source that plays once without a start,
and starts of such a source without bits 6 and 5: usage later.py tune..."""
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
    once = {n for n, s in enumerate(tune.sources) if s and s[2] == s[1]}
    last = [None] * 4
    kinds, gaps = {}, []
    for k, row in enumerate(tune.rows):
        for i in range(4):
            if not tune.effects & 1 << i:
                continue
            c = 14 + 4 * i
            src, ctl, cnt = row[c + 1], row[c + 2], row[c + 3]
            cut = tune.cut_at is not None and row[tune.cut_at + i] & 0x80
            if src & 0x80:
                n = src & 0x7F
                if n in once and ctl & 0xE0 != 0xE0:
                    gaps.append((k, i, n, '%02x' % ctl, 'after', last[i]))
                was = last[i]
                last[i] = n
                if n == 0 and was in once:
                    kinds.setdefault('stop', []).append((k, i))
                continue
            if last[i] in once and (ctl & 0x80 or cnt or cut):
                if ctl & 0x80:
                    kind = 'reset' if ctl & 0x40 else 'select %d' % (ctl & 7)
                    if ctl & 0x20:
                        kind += '+place'
                    if cnt or ctl & 0x10:
                        kind += '+count'
                else:
                    kind = 'count' if cnt else ''
                if cut:
                    kind += '+cut'
                kinds.setdefault(kind, []).append((k, i))
    if kinds or gaps:
        print('%-44s %s' % (os.path.basename(p)[:44], {a: (len(b), b[:3]) for a, b in kinds.items()}))
        if gaps:
            print('      gaps %d %s' % (len(gaps), gaps[:4]))
