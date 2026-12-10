"""fv.py over the stage 2d set: square-sync 1,538 frames, the rest 300."""
import sys, os
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
import set as s
import fv
from common import *
paths = s.tunes()
extra = []
for p in paths:
    b = os.path.basename(p)
    if 'deferred' in b and 'nodefer' not in b:
        extra.append(t.undeferred(p, WORK))
for p in paths + extra:
    n = 1538 if 'square-sync' in p else 300
    try:
        rows = fv.run(p, n)
        print('%s (%d frames): %s' % (os.path.basename(p)[:58], len(rows), fv.summary(rows)))
    except Exception as e:
        print('%s: %s' % (os.path.basename(p)[:58], e))
    sys.stdout.flush()
