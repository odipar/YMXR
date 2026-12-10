"""Frame values emitted a frame under A (every one the row sets) and B (those
of a register a copy record reads), outside the stretch's slots, on average
and at most."""
import sys, os
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
import fv
for p in sys.argv[1:]:
    rows = fv.run(p, 1538 if 'square-sync' in p else 300)
    a = [max(0, r['fv'] - r.get('w4w5', 0)) for r in rows]
    b = [max(0, r['fv-copied'] - r.get('w4w5', 0)) for r in rows]
    print('%-44s A %.2f/%d B %.2f/%d' % (os.path.basename(p)[:44], sum(a) / len(a), max(a), sum(b) / len(b), max(b)))
