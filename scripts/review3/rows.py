"""A tune's sources, claim list and the effect columns of every row that
sets one: usage rows.py tune"""
import os, sys
D = '/private/tmp/claude-504/s/030295990810/scratchpad/review3'
p = sys.argv[1]
sys.argv = ['test_ymxr.py']
sys.path.insert(0, D + '/tree/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
file, _ = t.convert(p, D + '/work')
tune = t.Tune(t.bind(file, D + '/work'), D + '/work')
print('R %d RR %d rate %d effects %02X syncs %s claims %r' % (tune.R, tune.RR, tune.rate, tune.effects, tune.syncs, tune.claim_list))
for n, s in enumerate(tune.sources):
    if s is not None:
        print('  source %d: R %d RR %d %s' % (n, s[1], s[2], 'ONCE' if s[1] == s[2] else 'loop'))
for k, row in enumerate(tune.rows):
    eff = []
    for i in range(4):
        c = 14 + 4 * i
        tg, src, ctl, cnt = row[c:c + 4]
        m = row[30 + i] if len(row) > 30 + i else 0
        if src or ctl or cnt or m:
            eff.append('e%d src %02x ctl %02x cnt %3d map %02x' % (i, src, ctl, cnt, m))
    if eff:
        print('row %3d: %s' % (k, '; '.join(eff)))
