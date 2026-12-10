"""-split of one tune with per-frame figures: usage split1.py frames tune (ABS=1, MAP=1)."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
t.MOST_FRAMES = int(sys.argv[1])
plays, advs, rings, fixed = t.split_tune(sys.argv[2], WORK, plain, buffered, test_dtx)
both = [a + b for a, b in zip(advs, rings)]
n = len(plays)
f = int(os.environ.get('F', '398'))
print('frames %d plain avg %.0f most %d; both avg %.0f most %d; over avg %.0f most %.0f' % (
    n, sum(plays) / n, max(plays), sum(both) / n, max(both), sum(both) / n - sum(plays) / n,
    max(both) - max(plays)))
print('allowed avg F+25%% = %.0f, most F+40%% = %.0f (F=%d)' % (f + 0.25 * sum(plays) / n, f + 0.4 * max(plays), f))
import json; json.dump({"plays": plays, "advs": advs, "rings": rings}, open(os.environ["OUT"], "w"))
top = sorted(range(n), key=lambda k: -both[k])[:6]
for k in top:
    print('  frame %d plain %d adv %d play %d both %d' % (k, plays[k], advs[k], rings[k], both[k]))
k = max(range(n), key=lambda k: plays[k])
print('  plain max frame %d plain %d both %d' % (k, plays[k], both[k]))
